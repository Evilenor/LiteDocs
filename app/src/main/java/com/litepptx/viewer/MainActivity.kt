// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentResolver
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.format.Formatter
import android.util.Log
import android.view.View
import android.widget.AbsListView
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.litepptx.viewer.pdf.PdfActions
import com.litepptx.viewer.pdf.PptxPdfExporter
import com.litepptx.viewer.office.OfficeKind
import com.litepptx.viewer.pptx.Deck
import com.litepptx.viewer.pptx.PptxParser
import com.litepptx.viewer.pptx.SlideRenderer
import com.litepptx.viewer.update.Updater
import java.io.File
import java.io.FileOutputStream
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executors
import java.util.zip.ZipFile

class MainActivity : Activity() {

    private lateinit var tvFileName: TextView
    private lateinit var btnBack: ImageButton
    private lateinit var tvSlideCounter: TextView
    private lateinit var list: ZoomableListView
    private lateinit var progressBar: ProgressBar
    private lateinit var emptyState: View
    private lateinit var updateBar: View
    private lateinit var tvUpdate: TextView
    private lateinit var btnUpdate: Button
    private lateinit var moreBadge: View
    private val net = Executors.newSingleThreadExecutor()
    private val exportPool = Executors.newSingleThreadExecutor()
    @Volatile private var exportBusy = false
    @Volatile private var exportCancel = false
    private var exportFile: File? = null
    private var updInfo: Updater.Info? = null
    private var updFile: File? = null
    @Volatile private var updBusy = false
    @Volatile private var updChecking = false
    private var pendingInstall = false
    @Volatile private var updCancel = false

    private lateinit var donateCard: View
    private lateinit var ivHeart: View
    private lateinit var recentSection: View
    private lateinit var recentList: LinearLayout
    private lateinit var continueCard: View
    private lateinit var tvContinueName: TextView
    private lateinit var tvContinueMeta: TextView
    private lateinit var pbContinue: ProgressBar
    private lateinit var ivContinueIcon: ImageView
    private lateinit var bookmarkSection: View
    private lateinit var bookmarkList: LinearLayout
    private lateinit var tvBookmarkEmpty: TextView
    private lateinit var btnNotes: TextView
    private var curSlide = 0
    private var startAt = 0
    private var loadingFromRecent = false
    private var openedFromHome = false
    private var keepAwake = false
    private var night = false
    private var overlayTheme = 0
    private var searchGen = 0
    private var recentSort = 0 // 0 recency, 1 name, 2 type
    private var firstShownAt = 0L // elapsedRealtime when the first deck was shown
    private var recentsLogged = false // one log line per launch, not per refresh
    private lateinit var dimOverlay: View

    /** A slow double-beat on the heart, only while the start screen is visible. */
    private val heartbeat = object : Runnable {
        override fun run() {
            if (isFinishing || !donateCard.isShown) {
                ui.postDelayed(this, 1500)
                return
            }
            ivHeart.animate().scaleX(1.22f).scaleY(1.22f).setDuration(260).withEndAction {
                ivHeart.animate().scaleX(1f).scaleY(1f).setDuration(260).withEndAction {
                    ivHeart.animate().scaleX(1.12f).scaleY(1.12f).setDuration(200).withEndAction {
                        ivHeart.animate().scaleX(1f).scaleY(1f).setDuration(300).withEndAction {
                            ui.postDelayed(this, 1400)
                        }.start()
                    }.start()
                }.start()
            }.start()
        }
    }

    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var token = 0
    private var currentUri: Uri? = null
    private var deck: Deck? = null
    private var adapter: SlideAdapter? = null
    private var slideCount = 0

    private val hideCounter = Runnable {
        tvSlideCounter.animate().alpha(0f).setDuration(250).withEndAction {
            tvSlideCounter.visibility = View.GONE
        }.start()
    }

    /** The silent update check, deferred until the first screen is up (see onResume). */
    private val deferredUpdateCheck = Runnable {
        if (!isFinishing) checkUpdate(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Startup timing (logcat, tag LiteDocs): measure on a real device with
        // `adb logcat -s LiteDocs` and compare against v1.7.0.
        val t0 = SystemClock.elapsedRealtime()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        UiHelper.applyInsets(findViewById(R.id.root))

        tvFileName = findViewById(R.id.tvFileName)
        btnBack = findViewById(R.id.btnBack)
        tvSlideCounter = findViewById(R.id.tvSlideCounter)
        btnNotes = findViewById(R.id.btnNotes)
        list = findViewById(R.id.listSlides)
        progressBar = findViewById(R.id.progressBar)
        emptyState = findViewById(R.id.emptyState)
        updateBar = findViewById(R.id.updateBar)
        tvUpdate = findViewById(R.id.tvUpdate)
        btnUpdate = findViewById(R.id.btnUpdate)
        moreBadge = findViewById(R.id.moreBadge)
        dimOverlay = findViewById(R.id.dimOverlay)
        overlayTheme = UiHelper.overlayTheme(this)
        night = overlayTheme == 2
        UiHelper.applyReaderBrightness(this)
        applyNight()
        btnUpdate.setOnClickListener { onUpdateClick() }
        donateCard = findViewById(R.id.donateCard)
        ivHeart = findViewById(R.id.ivHeart)
        recentSection = findViewById(R.id.recentSection)
        recentList = findViewById(R.id.recentList)
        continueCard = findViewById(R.id.continueCard)
        tvContinueName = findViewById(R.id.tvContinueName)
        tvContinueMeta = findViewById(R.id.tvContinueMeta)
        pbContinue = findViewById(R.id.pbContinue)
        ivContinueIcon = findViewById(R.id.ivContinueIcon)
        bookmarkSection = findViewById(R.id.bookmarkSection)
        bookmarkList = findViewById(R.id.bookmarkList)
        tvBookmarkEmpty = findViewById(R.id.tvBookmarkEmpty)
        recentSort = getSharedPreferences("lite", MODE_PRIVATE).getInt("recent_sort", 0)
        donateCard.setOnClickListener { openDonate() }
        findViewById<TextView>(R.id.copyrightText).text =
            getString(R.string.about_footer, Updater.installedVersion(this))
        findViewById<View>(R.id.tvRecentClear).setOnClickListener {
            RecentStore.clear(this)
            renderRecent()
        }

        btnBack.setOnClickListener { onBackPressed() }
        btnBack.visibility = View.INVISIBLE
        findViewById<ImageButton>(R.id.btnMore).setOnClickListener { showMenu(it) }
        findViewById<View>(R.id.btnOpenFile).setOnClickListener { pickFile() }
        findViewById<View>(R.id.btnImagesPdf).setOnClickListener { openPdfMaker() }
        findViewById<View>(R.id.btnScan).setOnClickListener { openScanner(false) }
        findViewById<View>(R.id.btnIdCard).setOnClickListener { openScanner(true) }
        findViewById<View>(R.id.btnOpenPdf).setOnClickListener { pickPdf() }
        findViewById<View>(R.id.btnPdfTools).setOnClickListener {
            startActivity(Intent(this, PdfToolsActivity::class.java))
        }
        findViewById<View>(R.id.btnOpenDoc).setOnClickListener { pickFile() }
        findViewById<View>(R.id.btnLibrary).setOnClickListener {
            startActivity(Intent(this, LibraryActivity::class.java))
        }
        findViewById<View>(R.id.btnQuotes).setOnClickListener {
            startActivity(Intent(this, QuotesActivity::class.java))
        }
        tvSlideCounter.setOnClickListener { goToSlide() }
        btnNotes.setOnClickListener { showNotes() }

        list.setOnScrollListener(object : AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: AbsListView, scrollState: Int) {}
            override fun onScroll(view: AbsListView, first: Int, visible: Int, total: Int) {
                if (slideCount == 0) return
                val pos = list.centeredPosition()
                curSlide = pos
                showCounter("${pos + 1} / $slideCount")
                syncNotesBadge()
            }
        })

        // Housekeeping off the start path: the app is usable while it runs.
        io.execute {
            // Remove files left behind by an earlier, killed process.
            try {
                cacheDir.listFiles()?.forEach { if (it.name.startsWith("doc-")) it.delete() }
            } catch (_: Throwable) { }
            try { Updater.cleanup(this) } catch (_: Throwable) { }
        }

        val saved = savedInstanceState?.getString("uri")
        val savedSlide = savedInstanceState?.getInt("slide", 0) ?: 0
        val extUri = uriFrom(intent)
        val uri = extUri ?: saved?.let { Uri.parse(it) }
        if (uri != null && extUri != null && routeExternal(uri, intent)) {
            finish()
            return
        }
        if (uri != null) {
            openedFromHome = savedInstanceState?.getBoolean("fromHome", false) ?: false
            load(uri, fromRecent = false, resumeSlide = savedSlide, fromHome = openedFromHome)
        } else {
            renderRecent()
        }

        // Show a known pending update straight away (and a finished download), then let onResume
        // look for a newer one. Nothing is forgotten when the app is closed.
        Updater.loadPending(this)?.let { showUpdate(it) }
        Log.d("LiteDocs", "onCreate total ${SystemClock.elapsedRealtime() - t0}ms")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        uriFrom(intent)?.let { uri ->
            if (!routeExternal(uri, intent)) {
                load(uri, fromRecent = false, resumeSlide = 0, fromHome = false)
            }
        }
    }

    /**
     * Hands OFFICE and PDF files to their own viewers. Returns true when the
     * intent was routed away (the caller should finish MainActivity).
     */
    private fun routeExternal(uri: Uri, intent: Intent?): Boolean {
        val kind = kindOf(uri, intent?.type)
        return when (kind) {
            OfficeKind.OFFICE -> {
                startActivity(
                    Intent(this, OfficeViewerActivity::class.java).apply {
                        action = Intent.ACTION_VIEW
                        setData(uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                )
                true
            }
            OfficeKind.PDF -> {
                openPdfViewer(uri)
                true
            }
            OfficeKind.COMIC -> {
                startActivity(
                    Intent(this, ComicViewerActivity::class.java).apply {
                        action = Intent.ACTION_VIEW
                        setData(uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                )
                true
            }
            else -> false
        }
    }

    private fun kindOf(uri: Uri, mime: String?): OfficeKind {
        val byName = OfficeKind.fromName(UiHelper.displayName(this, uri) ?: uri.lastPathSegment)
        if (byName != OfficeKind.UNSUPPORTED) return byName
        return when (mime) {
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.ms-powerpoint.presentation.macroEnabled.12",
            "application/vnd.ms-powerpoint.presentation.macroenabled.12",
            "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
            "application/vnd.openxmlformats-officedocument.presentationml.template" -> OfficeKind.PPTX
            "application/pdf" -> OfficeKind.PDF
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-word.document.macroEnabled.12",
            "application/vnd.ms-word.document.macroenabled.12",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.template",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-excel.sheet.macroEnabled.12",
            "application/vnd.ms-excel.sheet.macroenabled.12",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.template",
            "application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint",
            "text/plain", "text/csv", "text/html", "application/xhtml+xml",
            "application/x-mobipocket-ebook", "application/vnd.amazon.ebook",
            "application/rtf", "text/markdown",
            "application/epub+zip", "application/fb2+xml",
            "application/vnd.oasis.opendocument.text",
            "application/vnd.oasis.opendocument.text-template",
            "application/vnd.oasis.opendocument.text-flat-xml" -> OfficeKind.OFFICE
            "application/x-cbz" -> OfficeKind.COMIC
            else -> OfficeKind.UNSUPPORTED
        }
    }

    private fun openPdfViewer(uri: Uri) {
        val view = Intent(this, PdfViewerActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(view)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.pdf_error_open, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        currentUri?.let {
            outState.putString("uri", it.toString())
            outState.putInt("slide", curSlide)
            outState.putBoolean("fromHome", openedFromHome)
        }
    }

    override fun onResume() {
        super.onResume()
        if (deck == null) renderRecent()
        ui.removeCallbacks(heartbeat)
        ui.postDelayed(heartbeat, 900)
        // Back from Android's "allow installs from this app" screen: carry on with the install.
        val ready = updFile
        if (pendingInstall && ready != null && Updater.canInstall(this)) {
            pendingInstall = false
            install(ready)
        } else {
            // The silent check used to run here and hold up the first draw; it
            // now waits until the first screen is up (the network call itself
            // already ran on the net executor).
            ui.removeCallbacks(deferredUpdateCheck)
            ui.postDelayed(deferredUpdateCheck, 1200)
        }
    }

    override fun onPause() {
        currentUri?.let { if (slideCount > 0) RecentStore.setLast(this, it.toString(), curSlide) }
        ui.removeCallbacks(heartbeat)
        ui.removeCallbacks(deferredUpdateCheck) // never check while backgrounded
        ivHeart.animate().cancel()
        ivHeart.scaleX = 1f
        ivHeart.scaleY = 1f
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            list.isZoomed() -> list.resetZoom()
            deck != null && openedFromHome -> closeDeck()
            else -> finish()
        }
    }

    override fun onDestroy() {
        token++
        exportCancel = true
        ui.removeCallbacksAndMessages(null)
        adapter?.release()
        deck?.close()
        io.shutdownNow()
        net.shutdownNow()
        exportPool.shutdownNow()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ intents

    private fun uriFrom(i: Intent?): Uri? {
        if (i == null) return null
        if (i.action == Intent.ACTION_SEND) {
            return if (Build.VERSION.SDK_INT >= 33) {
                i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                i.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }
        }
        return i.data
    }

    private fun pickFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf(
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "application/vnd.ms-powerpoint.presentation.macroEnabled.12",
                    "application/vnd.ms-powerpoint.presentation.macroenabled.12",
                    "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
                    "application/vnd.openxmlformats-officedocument.presentationml.template",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.ms-word.document.macroEnabled.12",
                    "application/vnd.ms-word.document.macroenabled.12",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.template",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-excel.sheet.macroEnabled.12",
                    "application/vnd.ms-excel.sheet.macroenabled.12",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.template",
                    "application/msword",
                    "application/vnd.ms-excel",
                    "application/vnd.ms-powerpoint",
                    "text/plain",
                    "text/csv",
                    "text/html",
                    "application/xhtml+xml",
                    "application/x-mobipocket-ebook",
                    "application/vnd.amazon.ebook",
                    "application/rtf",
                    "text/markdown",
                    "application/epub+zip",
                    "application/fb2+xml",
                    "application/vnd.oasis.opendocument.text",
                    "application/vnd.oasis.opendocument.text-template",
                    "application/vnd.oasis.opendocument.text-flat-xml",
                    "application/x-cbz",
                    "application/octet-stream"
                )
            )
        }
        try {
            startActivityForResult(i, REQ_OPEN)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.error_loading, Toast.LENGTH_SHORT).show()
        }
    }

    private fun pickPdf() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
        }
        try {
            startActivityForResult(i, REQ_OPEN_PDF)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.pdf_error_open, Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_OPEN && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {
                }
                when (kindOf(uri, null)) {
                    OfficeKind.PPTX -> {
                        val saved = RecentStore.find(this, uri.toString())?.last ?: 0
                        load(uri, fromRecent = false, resumeSlide = saved, fromHome = true)
                    }
                    OfficeKind.PDF -> openPdfViewer(uri)
                    OfficeKind.OFFICE -> {
                        try {
                            startActivity(
                                Intent(this, OfficeViewerActivity::class.java).apply {
                                    action = Intent.ACTION_VIEW
                                    setData(uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            )
                        } catch (_: Exception) {
                            Toast.makeText(this, R.string.error_loading, Toast.LENGTH_SHORT).show()
                        }
                    }
                    OfficeKind.COMIC -> {
                        try {
                            startActivity(
                                Intent(this, ComicViewerActivity::class.java).apply {
                                    action = Intent.ACTION_VIEW
                                    setData(uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            )
                        } catch (_: Exception) {
                            Toast.makeText(this, R.string.error_loading, Toast.LENGTH_SHORT).show()
                        }
                    }
                    OfficeKind.UNSUPPORTED -> Toast.makeText(this, R.string.error_loading, Toast.LENGTH_SHORT).show()
                }
            }
        }
        if (requestCode == REQ_OPEN_PDF && resultCode == RESULT_OK) {
            data?.data?.let { uri -> openPdfViewer(uri) }
        }
        if (requestCode == REQ_SAVE && resultCode == RESULT_OK) {
            val dest = data?.data
            val f = exportFile
            if (dest != null && f != null) {
                try {
                    exportPool.execute {
                        val ok = PdfActions.copyTo(this, f, dest)
                        ui.post { toastSaved(ok) }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun showMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menuInflater.inflate(R.menu.viewer_menu, popup.menu)
        val hasDeck = deck != null
        val menu = popup.menu
        menu.findItem(R.id.action_goto)?.isVisible = hasDeck && slideCount > 1
        menu.findItem(R.id.action_bookmark)?.apply {
            isVisible = hasDeck
            isChecked = currentUri?.let { BookmarkStore.find(this@MainActivity, it.toString(), curSlide) } != null
        }
        menu.findItem(R.id.action_search)?.isVisible = hasDeck
        menu.findItem(R.id.action_notes)?.isVisible = hasDeck
        menu.findItem(R.id.action_share_slide)?.isVisible = hasDeck
        menu.findItem(R.id.action_export_pdf)?.isVisible = hasDeck
        menu.findItem(R.id.action_share)?.isVisible = hasDeck
        menu.findItem(R.id.action_reset_zoom)?.isVisible = hasDeck
        menu.findItem(R.id.action_keep_awake)?.apply {
            isVisible = hasDeck
            isChecked = keepAwake
        }
        menu.findItem(R.id.action_reading)?.isVisible = hasDeck
        menu.findItem(R.id.action_night_mode)?.isChecked = night
        // While an update is waiting, the menu entry becomes the action itself.
        updInfo?.let { u ->
            menu.findItem(R.id.action_check_update)?.title = getString(
                if (updFile != null) R.string.menu_install_update else R.string.menu_get_update, u.version
            )
        }
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_open -> { pickFile(); true }
                R.id.action_open_doc -> { pickFile(); true }
                R.id.action_pdf_tools -> {
                    startActivity(Intent(this, PdfToolsActivity::class.java))
                    true
                }
                R.id.action_global_search -> { searchAllFiles(); true }
                R.id.action_library -> {
                    startActivity(Intent(this, LibraryActivity::class.java))
                    true
                }
                R.id.action_quotes -> {
                    startActivity(Intent(this, QuotesActivity::class.java))
                    true
                }
                R.id.action_sort_recents -> { showSortDialog(); true }
                R.id.action_goto -> { goToSlide(); true }
                R.id.action_bookmark -> { toggleBookmark(); true }
                R.id.action_search -> { searchSlides(); true }
                R.id.action_notes -> { showNotes(); true }
                R.id.action_share_slide -> { shareCurrentSlide(); true }
                R.id.action_images_pdf -> { openPdfMaker(); true }
                R.id.action_scan -> { openScanner(false); true }
                R.id.action_open_pdf -> { pickPdf(); true }
                R.id.action_export_pdf -> { exportPdf(); true }
                R.id.action_check_update -> { if (updInfo != null) onUpdateClick() else checkUpdate(true); true }
                R.id.action_donate -> { openDonate(); true }
                R.id.action_share -> { share(); true }
                R.id.action_reset_zoom -> { list.resetZoom(); true }
                R.id.action_reading -> { showReadingPanel(); true }
                R.id.action_night_mode -> {
                    applyOverlayTheme(if (overlayTheme == 2) 0 else 2)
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

    /** Night mode dims the rendered slides; the home screen is already dark. */
    private fun applyNight() {
        UiHelper.applyOverlayTheme(dimOverlay, overlayTheme)
    }

    private fun applyOverlayTheme(idx: Int) {
        overlayTheme = idx
        night = idx == 2
        UiHelper.setOverlayTheme(this, idx)
        applyNight()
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
            textScalePercent = null,
            initialKeepAwake = keepAwake,
            onTheme = { applyOverlayTheme(it) },
            onKeepAwake = { on ->
                keepAwake = on
                UiHelper.setKeepAwake(this, on)
            }
        )
    }

    private fun openPdfMaker() {
        startActivity(Intent(this, PdfMakerActivity::class.java))
    }

    private fun openScanner(idCard: Boolean) {
        startActivity(
            Intent(this, ScanActivity::class.java)
                .putExtra(ScanActivity.EXTRA_AUTO, !idCard)
                .putExtra(ScanActivity.EXTRA_ID_CARD, idCard)
        )
    }

    // ------------------------------------------------------------------ viewer tools

    private fun goToSlide() {
        if (slideCount <= 1) return
        UiHelper.showGoToDialog(this, R.string.goto_title, slideCount, curSlide) { jumpTo(it) }
    }

    private fun jumpTo(pos: Int) {
        if (slideCount <= 0) return
        val target = pos.coerceIn(0, slideCount - 1)
        curSlide = target
        list.resetZoom()
        list.setSelection(target)
        showCounter("${target + 1} / $slideCount")
        syncNotesBadge()
    }

    private fun syncNotesBadge() {
        val hasNotes = !deck?.slides?.getOrNull(curSlide)?.notes.isNullOrBlank()
        btnNotes.visibility = if (hasNotes) View.VISIBLE else View.GONE
    }

    private fun showNotes() {
        val notes = deck?.slides?.getOrNull(curSlide)?.notes
        if (notes.isNullOrBlank()) {
            Toast.makeText(this, R.string.notes_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle(getString(R.string.notes_title, curSlide + 1))
            .setMessage(notes)
            .setPositiveButton(R.string.ok, null)
            .show()
        dlg.findViewById<TextView>(android.R.id.message)?.setTextIsSelectable(true)
    }

    private fun searchSlides() {
        val d = deck ?: return
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, 0)
        }
        val input = EditText(this).apply {
            hint = getString(R.string.search_hint)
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
                // Slides parse on demand now, so the scan runs off the main thread;
                // the progress bar is reused while it works.
                val myDeck = d
                val myToken = token
                progressBar.visibility = View.VISIBLE
                try {
                    io.execute {
                        val hits = ArrayList<Pair<Int, String>>()
                        for ((i, s) in myDeck.slides.withIndex()) {
                            val txt = s.textContent()
                            val idx = txt.indexOf(q, ignoreCase = true)
                            if (idx >= 0) {
                                val from = (idx - 18).coerceAtLeast(0)
                                val to = (idx + q.length + 38).coerceAtMost(txt.length)
                                val snippet = (if (from > 0) "…" else "") + txt.substring(from, to) + (if (to < txt.length) "…" else "")
                                hits.add(i to getString(R.string.search_match, i + 1, snippet))
                            }
                        }
                        ui.post {
                            progressBar.visibility = View.GONE
                            if (myToken != token || deck !== myDeck || isFinishing) return@post
                            when {
                                hits.isEmpty() -> Toast.makeText(this, R.string.search_none, Toast.LENGTH_SHORT).show()
                                hits.size == 1 -> jumpTo(hits[0].first)
                                else -> AlertDialog.Builder(this)
                                    .setTitle(getString(R.string.menu_search) + " (${hits.size})")
                                    .setItems(hits.map { it.second }.toTypedArray()) { _, which -> jumpTo(hits[which].first) }
                                    .show()
                            }
                        }
                    }
                } catch (_: Exception) {
                    progressBar.visibility = View.GONE
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ------------------------------------------------------------------ global search

    /** Searches the text of every recent file; PDFs are excluded (no text extraction). */
    private fun searchAllFiles() {
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val hasFiles = RecentStore.load(this).isNotEmpty()
        val input = EditText(this).apply {
            hint = getString(R.string.global_search_hint)
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
        }
        val progress = ProgressBar(this).apply {
            isIndeterminate = true
            visibility = View.GONE
        }
        val status = TextView(this).apply {
            text = getString(if (hasFiles) R.string.global_search_min else R.string.global_search_no_files)
            setPadding(0, (12 * dp).toInt(), 0, 0)
        }
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(results) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * dp).toInt(), pad, 0)
            addView(input)
            addView(progress)
            addView(status)
            addView(scroll)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.global_search_title)
            .setView(box)
            .setNegativeButton(R.string.cancel, null)
            .create()
        val runSearch = Runnable {
            if (!dialog.isShowing) return@Runnable
            val q = input.text.toString().trim()
            val my = ++searchGen
            if (!hasFiles) {
                status.text = getString(R.string.global_search_no_files)
                return@Runnable
            }
            if (q.length < 2) {
                progress.visibility = View.GONE
                status.visibility = View.VISIBLE
                status.text = getString(R.string.global_search_min)
                results.removeAllViews()
                return@Runnable
            }
            progress.visibility = View.VISIBLE
            status.visibility = View.VISIBLE
            status.text = getString(R.string.global_search_searching)
            results.removeAllViews()
            io.execute {
                val hits = GlobalSearch.search(this, q)
                ui.post {
                    if (my != searchGen || !dialog.isShowing) return@post
                    progress.visibility = View.GONE
                    results.removeAllViews()
                    if (hits.isEmpty()) {
                        status.visibility = View.VISIBLE
                        status.text = getString(R.string.global_search_none)
                    } else {
                        status.visibility = View.GONE
                        for (h in hits) results.addView(globalHitRow(h, dialog, results))
                    }
                }
            }
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                ui.removeCallbacks(runSearch)
                ui.postDelayed(runSearch, 300)
            }
        })
        dialog.show()
        input.requestFocus()
    }

    private fun globalHitRow(h: GlobalHit, dialog: AlertDialog, parent: LinearLayout): View {
        val row = layoutInflater.inflate(R.layout.item_recent, parent, false)
        row.findViewById<TextView>(R.id.tvRecentName).text = h.name
        row.findViewById<TextView>(R.id.tvRecentMeta).text = "${h.label} · ${h.snippet}"
        row.findViewById<View>(R.id.btnRecentRemove).visibility = View.GONE
        row.setOnClickListener {
            dialog.dismiss()
            // A search hit opens exactly like a bookmark at the same position.
            openBookmark(BookmarkStore.Entry(h.uri, h.name, h.kind, h.pos, h.label, 0L, h.sheet))
        }
        return row
    }

    private fun shareCurrentSlide() {
        val d = deck ?: return
        val slide = d.slides.getOrNull(curSlide) ?: return
        val n = curSlide + 1
        try {
            exportPool.execute {
                var f: File? = null
                try {
                    val dir = File(cacheDir, "pdf").apply { mkdirs() }
                    val out = File(dir, "Slide_$n.png")
                    val bmp = SlideRenderer(d).render(slide, 1600)
                    try {
                        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    } finally {
                        bmp.recycle()
                    }
                    f = out
                } catch (t: Throwable) {
                    android.util.Log.w("LiteDocs", "slide share failed", t)
                }
                val done = f
                ui.post {
                    if (isFinishing) return@post
                    if (done != null) PdfActions.shareImage(this, done, getString(R.string.menu_share_slide))
                    else Toast.makeText(this, R.string.error_loading, Toast.LENGTH_SHORT).show()
                }
            }
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ export as PDF

    private fun exportPdf() {
        val d = deck
        if (d == null) {
            Toast.makeText(this, R.string.export_open_first, Toast.LENGTH_SHORT).show()
            return
        }
        if (exportBusy) return
        exportBusy = true
        exportCancel = false
        val n = d.slides.size
        val base = (UiHelper.displayName(this, currentUri ?: Uri.EMPTY) ?: "")
            .removeSuffix(".pptx").removeSuffix(".PPTX")
            .replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "Presentation" }
        val name = "$base.pdf"
        val my = token
        val dlg = android.app.AlertDialog.Builder(this)
            .setMessage(getString(R.string.export_working, 1, n))
            .setNegativeButton(R.string.cancel) { _, _ -> exportCancel = true }
            .setCancelable(false)
            .create()
        dlg.show()
        try {
            exportPool.execute {
                val dir = File(cacheDir, "pdf").apply { mkdirs() }
                dir.listFiles()?.forEach {
                    if (System.currentTimeMillis() - it.lastModified() > 3_600_000L) it.delete()
                }
                val f = File(dir, name)
                var res: PptxPdfExporter.Result? = null
                var failed = false
                try {
                    res = PptxPdfExporter.export(d, f, base,
                        { i -> ui.post { if (dlg.isShowing) dlg.setMessage(getString(R.string.export_working, i + 1, n)) } },
                        { exportCancel || isFinishing || token != my })
                } catch (t: Throwable) {
                    android.util.Log.w("LiteDocs", "export failed", t)
                    failed = true
                }
                val r = res
                ui.post {
                    exportBusy = false
                    try { dlg.dismiss() } catch (_: Exception) {}
                    when {
                        isFinishing || token != my -> {}
                        failed -> Toast.makeText(this, R.string.error_pdf, Toast.LENGTH_LONG).show()
                        r != null -> showExported(f, r)
                    }
                }
            }
        } catch (_: Exception) {
            exportBusy = false
            try { dlg.dismiss() } catch (_: Exception) {}
        }
    }

    private fun showExported(f: File, r: PptxPdfExporter.Result) {
        exportFile = f
        PdfActions.showResult(this, f, r.pages, r.bytes) { saveExported(it) }
    }

    private fun saveExported(f: File) {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                exportPool.execute {
                    val ok = PdfActions.saveToDownloads(this, f)
                    ui.post { toastSaved(ok) }
                }
            } catch (_: Exception) {
            }
        } else {
            try {
                startActivityForResult(PdfActions.createDocumentIntent(f.name), REQ_SAVE)
            } catch (_: Exception) {
            }
        }
    }

    private fun toastSaved(ok: Boolean) {
        if (isFinishing) return
        Toast.makeText(this, if (ok) R.string.saved_downloads else R.string.error_pdf, Toast.LENGTH_SHORT).show()
    }

    /** Opens the support page in the browser. The app itself sends nothing. */
    private fun openDonate() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DONATE_URL)))
        } catch (_: Exception) {
            Toast.makeText(this, DONATE_URL, Toast.LENGTH_LONG).show()
        }
    }

    private fun share() {
        val uri = currentUri ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(send, getString(R.string.menu_share)))
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ updates

    /** Looks for a newer GitHub release. Silent on launch, reports the outcome when the user asked. */
    private fun checkUpdate(manual: Boolean) {
        if (updBusy || updChecking) return
        val prefs = getSharedPreferences("lite", MODE_PRIVATE)
        // Silent checks (on launch and when coming back to the app) run at most every 6 hours.
        if (!manual && System.currentTimeMillis() - prefs.getLong("upd_check", 0L) < 6 * 3600_000L) return
        updChecking = true
        try {
            net.execute {
                var info: Updater.Info? = null
                var failed = false
                try {
                    info = Updater.check(this)
                } catch (t: Throwable) {
                    failed = true
                }
                val found = info
                if (!failed) {
                    prefs.edit().putLong("upd_check", System.currentTimeMillis()).apply()
                    if (found != null) Updater.savePending(this, found) else Updater.clearPending(this)
                }
                ui.post {
                    updChecking = false
                    if (isFinishing || updBusy) return@post
                    if (found != null) {
                        showUpdate(found)
                    } else if (!failed) {
                        // Nothing newer than what is installed: drop any stale bar.
                        updInfo = null
                        updFile = null
                        updateBar.visibility = View.GONE
                        moreBadge.visibility = View.GONE
                    }
                    if (found == null && manual) {
                        val msg = if (failed) getString(R.string.update_check_failed)
                        else getString(R.string.update_up_to_date, Updater.installedVersion(this))
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } catch (_: Exception) {
            updChecking = false
        }
    }

    /** Shows the update bar: "Update" when it still has to be downloaded, "Install" when it is already on the phone. */
    private fun showUpdate(info: Updater.Info) {
        if (updInfo?.version != info.version || updFile == null) {
            updFile = Updater.readyFile(this, info)
        }
        updInfo = info
        tvUpdate.setOnClickListener { showWhatsNew() }
        if (updFile != null) {
            tvUpdate.text = getString(R.string.update_ready, info.version)
            btnUpdate.text = getString(R.string.update_install)
        } else {
            tvUpdate.text = getString(R.string.update_available, info.version)
            btnUpdate.text = getString(R.string.update)
        }
        btnUpdate.isEnabled = true
        updateBar.visibility = View.VISIBLE
        moreBadge.visibility = View.VISIBLE
    }

    private fun showWhatsNew() {
        val info = updInfo ?: return
        if (info.notes.isEmpty()) return
        // Release notes are Markdown; show them as plain, lightly cleaned text.
        val text = info.notes.replace(Regex("(?m)^#+\\s*"), "").replace("**", "").replace("`", "")
            .replace(Regex("\\[([^\\]]+)\\]\\(([^)]+)\\)"), "$1")
        android.app.AlertDialog.Builder(this)
            .setTitle(getString(R.string.whats_new, info.version))
            .setMessage(text)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    private fun onUpdateClick() {
        val ready = updFile
        if (ready != null && ready.isFile) {
            install(ready)
            return
        }
        if (ready != null) {
            // The saved APK is gone (storage cleaned): go back to "Update" and download again.
            updFile = null
            updInfo?.let { showUpdate(it) }
        }
        val info = updInfo ?: return
        if (updBusy) {
            updCancel = true
            btnUpdate.isEnabled = false
            return
        }
        updBusy = true
        updCancel = false
        btnUpdate.text = getString(R.string.update_cancel)
        tvUpdate.text = getString(R.string.update_downloading, 0)
        try {
            net.execute {
                var file: File? = null
                try {
                    file = Updater.download(
                        this, info,
                        { done, total ->
                            val pct = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
                            ui.post { tvUpdate.text = getString(R.string.update_downloading, pct) }
                        },
                        { isFinishing || updCancel }
                    )
                } catch (t: Throwable) {
                    android.util.Log.w("LiteDocs", "update download failed", t)
                }
                val done = file
                ui.post {
                    updBusy = false
                    if (isFinishing) return@post
                    if (done == null) {
                        if (updCancel) {
                            tvUpdate.text = getString(R.string.update_available, info.version)
                        } else {
                            tvUpdate.text = getString(R.string.update_failed)
                        }
                        btnUpdate.text = getString(R.string.update)
                        btnUpdate.isEnabled = true
                    } else {
                        updFile = done
                        tvUpdate.text = getString(R.string.update_ready, info.version)
                        btnUpdate.text = getString(R.string.update_install)
                        btnUpdate.isEnabled = true
                        install(done)
                    }
                    updCancel = false
                }
            }
        } catch (_: Exception) {
            updBusy = false
            btnUpdate.text = getString(R.string.update)
        }
    }

    private fun install(f: File) {
        if (!Updater.canInstall(this)) {
            pendingInstall = true
            Toast.makeText(this, R.string.update_allow, Toast.LENGTH_LONG).show()
            try {
                startActivity(Updater.unknownSourcesIntent(this))
            } catch (_: Exception) {
            }
            return
        }
        try {
            startActivity(Updater.installIntent(f))
        } catch (_: Exception) {
            Toast.makeText(this, R.string.update_failed, Toast.LENGTH_SHORT).show()
        }
    }

    // ------------------------------------------------------------------ recent files

    private fun kindIcon(kind: String): Int = when (kind) {
        "doc" -> R.drawable.ic_doc_tile
        "sheet" -> R.drawable.ic_sheet_tile
        "pdf" -> R.drawable.ic_pdf_view
        "comic" -> R.drawable.ic_comic_tile
        else -> R.drawable.ic_file_ppt
    }

    private fun kindLabel(kind: String): String = getString(
        when (kind) {
            "doc" -> R.string.recent_kind_doc
            "sheet" -> R.string.recent_kind_sheet
            "pdf" -> R.string.recent_kind_pdf
            "comic" -> R.string.recent_kind_comic
            else -> R.string.recent_kind_pptx
        }
    )

    private fun openRecentEntry(e: RecentStore.Entry) {
        if (e.kind == "pptx") {
            load(Uri.parse(e.uri), fromRecent = true, resumeSlide = e.last, fromHome = true)
        } else {
            try {
                val target: Class<*> =
                    if (e.kind == "comic") ComicViewerActivity::class.java
                    else if (e.kind == "pdf") PdfViewerActivity::class.java
                    else OfficeViewerActivity::class.java
                startActivity(
                    Intent(this, target).apply {
                        action = Intent.ACTION_VIEW
                        setData(Uri.parse(e.uri))
                        putExtra(OfficeViewerActivity.EXTRA_POS, e.last)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                )
            } catch (_: Exception) {
                Toast.makeText(this, R.string.error_loading, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderRecent() {
        val entries = when (recentSort) {
            1 -> RecentStore.load(this).sortedBy { it.name.lowercase() }
            2 -> RecentStore.load(this).sortedWith(
                compareBy({ kindRank(it.kind) }, { it.name.lowercase() })
            )
            else -> RecentStore.load(this)
        }
        recentList.removeAllViews()
        // Continue reading hero: freshest file regardless of the list sort order.
        val latest = RecentStore.load(this).firstOrNull()
        if (latest == null) {
            continueCard.visibility = View.GONE
        } else {
            continueCard.visibility = View.VISIBLE
            tvContinueName.text = latest.name
            ivContinueIcon.setImageResource(kindIcon(latest.kind))
            val t = relativeTime(latest.time)
            if (latest.slides > 0) {
                val pct = ((latest.last + 1) * 100L / latest.slides).toInt().coerceIn(0, 100)
                tvContinueMeta.text = "${kindLabel(latest.kind)} · ${latest.last + 1}/${latest.slides} · $pct% · $t"
                pbContinue.max = 100
                pbContinue.progress = pct
                pbContinue.visibility = View.VISIBLE
            } else {
                tvContinueMeta.text = "${kindLabel(latest.kind)} · $t"
                pbContinue.visibility = View.GONE
            }
            continueCard.setOnClickListener { openRecentEntry(latest) }
        }
        if (entries.isEmpty()) {
            recentSection.visibility = View.GONE
            return
        }
        recentSection.visibility = View.VISIBLE
        if (!recentsLogged) {
            recentsLogged = true
            Log.d("LiteDocs", "recents rendered, ${entries.size} entries")
        }
        // The store keeps more (the library reads progress from it); home shows the freshest few.
        for (e in entries.take(8)) {
            val row = layoutInflater.inflate(R.layout.item_recent, recentList, false)
            row.findViewById<TextView>(R.id.tvRecentName).text = e.name
            val t = relativeTime(e.time)
            val countRes = when (e.kind) {
                "doc" -> R.plurals.recent_blocks
                "sheet" -> R.plurals.recent_rows
                else -> R.plurals.recent_slides
            }
            row.findViewById<TextView>(R.id.tvRecentMeta).text = if (e.last > 0 && e.slides > 0 && e.kind == "pptx") {
                getString(R.string.recent_resume, e.last + 1, e.slides, t)
            } else {
                val countStr = resources.getQuantityString(countRes, e.slides, e.slides)
                getString(R.string.recent_meta, countStr, t)
            }
            row.findViewById<ImageView>(R.id.ivRecentIcon).setImageResource(kindIcon(e.kind))
            val pb = row.findViewById<ProgressBar>(R.id.pbRecent)
            if (e.slides > 0) {
                pb.max = e.slides
                pb.progress = (e.last + 1).coerceIn(0, e.slides)
                pb.visibility = View.VISIBLE
            } else {
                pb.visibility = View.GONE
            }
            row.setOnClickListener { openRecentEntry(e) }
            row.setOnLongClickListener { showRecentDetails(e); true }
            row.findViewById<View>(R.id.btnRecentRemove).setOnClickListener {
                RecentStore.remove(this, e.uri)
                renderRecent()
            }
            recentList.addView(row)
        }
        renderBookmarks()
    }

    /** Recents sort order: presentations, documents, spreadsheets, PDFs, then name. */
    private fun kindRank(kind: String): Int = when (kind) {
        "pptx" -> 0
        "doc" -> 1
        "sheet" -> 2
        "pdf" -> 3
        else -> 4
    }

    private fun showSortDialog() {
        val items = arrayOf(
            getString(R.string.sort_recency),
            getString(R.string.sort_name),
            getString(R.string.sort_type)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.recent_sort)
            .setSingleChoiceItems(items, recentSort) { d, which ->
                recentSort = which
                getSharedPreferences("lite", MODE_PRIVATE).edit().putInt("recent_sort", recentSort).apply()
                renderRecent()
                d.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showRecentDetails(e: RecentStore.Entry) {
        val kindRes = when (e.kind) {
            "doc" -> R.string.recent_kind_doc
            "sheet" -> R.string.recent_kind_sheet
            "pdf" -> R.string.recent_kind_pdf
            else -> R.string.recent_kind_pptx
        }
        val countRes = when (e.kind) {
            "doc" -> R.plurals.recent_blocks
            "sheet" -> R.plurals.recent_rows
            else -> R.plurals.recent_slides
        }
        val lines = ArrayList<String>()
        lines += getString(R.string.recent_detail_type, getString(kindRes))
        if (e.slides > 0) {
            lines += getString(
                R.string.recent_detail_count,
                resources.getQuantityString(countRes, e.slides, e.slides)
            )
        }
        recentFileSize(Uri.parse(e.uri))?.let { lines += getString(R.string.recent_detail_size, it) }
        lines += getString(R.string.recent_detail_last, relativeTime(e.time))
        AlertDialog.Builder(this)
            .setTitle(e.name)
            .setMessage(lines.joinToString("\n"))
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    /** Human-readable size, or null when the file is gone or the size is unknowable. */
    private fun recentFileSize(uri: Uri): String? {
        return try {
            val size = when (uri.scheme) {
                ContentResolver.SCHEME_CONTENT -> contentResolver.query(
                    uri, arrayOf(OpenableColumns.SIZE), null, null, null
                )?.use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
                }
                ContentResolver.SCHEME_FILE -> File(uri.path ?: return null)
                    .let { if (it.exists()) it.length() else null }
                else -> null
            } ?: return null
            Formatter.formatShortFileSize(this, size)
        } catch (_: Exception) {
            null
        }
    }

    // ------------------------------------------------------------------ bookmarks

    private fun renderBookmarks() {
        val entries = BookmarkStore.load(this)
        bookmarkList.removeAllViews()
        tvBookmarkEmpty.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        for (e in entries) {
            val row = layoutInflater.inflate(R.layout.item_recent, bookmarkList, false)
            row.findViewById<TextView>(R.id.tvRecentName).text = e.name
            row.findViewById<TextView>(R.id.tvRecentMeta).text =
                getString(R.string.recent_meta, e.label, relativeTime(e.time))
            row.setOnClickListener { openBookmark(e) }
            row.setOnLongClickListener { deleteBookmark(e); true }
            row.findViewById<View>(R.id.btnRecentRemove).setOnClickListener { deleteBookmark(e) }
            bookmarkList.addView(row)
        }
    }

    private fun deleteBookmark(e: BookmarkStore.Entry) {
        BookmarkStore.remove(this, e.uri, e.pos, e.sheet)
        renderBookmarks()
    }

    private fun openBookmark(e: BookmarkStore.Entry) {
        val uri = Uri.parse(e.uri)
        try {
            when (e.kind) {
                "pdf" -> startActivity(Intent(this, PdfViewerActivity::class.java).apply {
                    data = uri
                    putExtra(PdfViewerActivity.EXTRA_NAME, e.name)
                    putExtra(PdfViewerActivity.EXTRA_POS, e.pos)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                })
                "doc", "sheet" -> startActivity(Intent(this, OfficeViewerActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    setData(uri)
                    putExtra(OfficeViewerActivity.EXTRA_POS, e.pos)
                    putExtra(OfficeViewerActivity.EXTRA_SHEET, e.sheet)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                })
                else -> load(uri, fromRecent = true, resumeSlide = e.pos, fromHome = true)
            }
        } catch (_: Exception) {
            Toast.makeText(this, R.string.error_loading, Toast.LENGTH_SHORT).show()
        }
    }

    /** Adds a bookmark at the current slide, or removes it if it is already there. */
    private fun toggleBookmark() {
        val uri = currentUri ?: return
        val existing = BookmarkStore.find(this, uri.toString(), curSlide)
        if (existing != null) {
            BookmarkStore.remove(this, uri.toString(), curSlide)
            Toast.makeText(this, R.string.bookmark_removed, Toast.LENGTH_SHORT).show()
        } else {
            BookmarkStore.add(
                this,
                BookmarkStore.Entry(
                    uri.toString(),
                    UiHelper.displayName(this, uri) ?: getString(R.string.app_name),
                    "pptx", curSlide,
                    BookmarkStore.label(this, "pptx", curSlide),
                    System.currentTimeMillis()
                )
            )
            Toast.makeText(this, R.string.bookmark_added, Toast.LENGTH_SHORT).show()
        }
        renderBookmarks()
    }

    private fun relativeTime(ms: Long): String {
        val diff = (System.currentTimeMillis() - ms).coerceAtLeast(0L)
        val min = diff / 60_000L
        val hr = diff / 3_600_000L
        val day = diff / 86_400_000L
        return when {
            min < 1 -> getString(R.string.time_now)
            hr < 1 -> getString(R.string.time_min, min.toInt())
            day < 1 -> getString(R.string.time_hour, hr.toInt())
            day < 14 -> getString(R.string.time_day, day.toInt())
            else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))
        }
    }

    private fun closeDeck() {
        currentUri?.let { if (slideCount > 0) RecentStore.setLast(this, it.toString(), curSlide) }
        token++
        adapter?.release()
        deck?.close()
        adapter = null
        deck = null
        currentUri = null
        slideCount = 0
        curSlide = 0
        openedFromHome = false
        list.resetZoom()
        list.adapter = null
        progressBar.visibility = View.GONE
        tvSlideCounter.visibility = View.GONE
        btnNotes.visibility = View.GONE
        tvFileName.setText(R.string.app_name)
        btnBack.visibility = View.INVISIBLE
        emptyState.visibility = View.VISIBLE
        renderRecent()
        ui.removeCallbacks(heartbeat)
        ui.postDelayed(heartbeat, 600)
    }

    // ------------------------------------------------------------------ loading

    private fun load(uri: Uri, fromRecent: Boolean = false, resumeSlide: Int = 0, fromHome: Boolean = false) {
        val my = ++token
        currentUri?.let { if (slideCount > 0) RecentStore.setLast(this, it.toString(), curSlide) }
        currentUri = uri
        startAt = resumeSlide
        loadingFromRecent = fromRecent
        openedFromHome = fromHome
        tvFileName.text = UiHelper.displayName(this, uri) ?: getString(R.string.app_name)
        btnBack.visibility = View.VISIBLE
        emptyState.visibility = View.GONE
        progressBar.visibility = View.VISIBLE
        tvSlideCounter.visibility = View.GONE
        btnNotes.visibility = View.GONE

        try {
            io.execute {
                var parsed: Deck? = null
                try {
                    // Copy to cache so slides/media can be read lazily with random access.
                    val f = File(cacheDir, "doc-$my.pptx")
                    val input = contentResolver.openInputStream(uri) ?: throw IllegalStateException()
                    input.use { src -> f.outputStream().use { dst -> src.copyTo(dst, 64 * 1024) } }
                    val zip = ZipFile(f)
                    parsed = try {
                        PptxParser(zip, f).parse()
                    } catch (t: Throwable) {
                        try { zip.close() } catch (_: Throwable) {}
                        f.delete()
                        throw t
                    }
                } catch (t: Throwable) {
                    android.util.Log.w("LiteDocs", "load failed", t)
                    parsed = null
                }
                val result = parsed
                ui.post {
                    if (my != token || isFinishing) {
                        result?.close()
                    } else if (result == null || result.slides.isEmpty()) {
                        result?.close()
                        showError(uri)
                    } else {
                        show(result, uri)
                    }
                }
            }
        } catch (_: Exception) {
            showError(uri)
        }
    }

    private fun show(d: Deck, uri: Uri) {
        adapter?.release()
        deck?.close()
        deck = d
        slideCount = d.slides.size
        val name = UiHelper.displayName(this, uri) ?: getString(R.string.app_name)
        tvFileName.text = name
        RecentStore.touch(this, uri.toString(), name, slideCount)

        val width = (resources.displayMetrics.widthPixels * 1.3f).toInt().coerceIn(1080, 1600)
        val a = SlideAdapter(this, d, width)
        a.attach(list)
        adapter = a
        val jump = startAt.coerceIn(0, slideCount - 1)
        curSlide = jump
        list.resetZoom()
        list.adapter = a
        list.setSelection(jump)
        progressBar.visibility = View.GONE
        showCounter("${jump + 1} / $slideCount")
        syncNotesBadge()
        // First deck on screen: the moment the app becomes useful. Compare
        // against v1.7.0 with `adb logcat -s LiteDocs`.
        if (firstShownAt == 0L) {
            firstShownAt = SystemClock.elapsedRealtime()
            Log.d("LiteDocs", "first deck shown, $slideCount slides")
        }
    }

    private fun showError(failedUri: Uri) {
        progressBar.visibility = View.GONE
        if (loadingFromRecent) {
            RecentStore.remove(this, failedUri.toString())
            loadingFromRecent = false
            Toast.makeText(this, R.string.recent_gone, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, R.string.error_loading, Toast.LENGTH_SHORT).show()
        }
        if (deck == null) {
            currentUri = null
            tvFileName.setText(R.string.app_name)
            btnBack.visibility = View.INVISIBLE
            emptyState.visibility = View.VISIBLE
            renderRecent()
        }
    }

    private fun showCounter(text: String) {
        ui.removeCallbacks(hideCounter)
        tvSlideCounter.animate().cancel()
        tvSlideCounter.text = text
        tvSlideCounter.alpha = 1f
        tvSlideCounter.visibility = View.VISIBLE
        ui.postDelayed(hideCounter, 1800)
    }

    private companion object {
        const val REQ_OPEN = 1001
        const val REQ_SAVE = 1002
        const val REQ_OPEN_PDF = 1003
        const val DONATE_URL = "https://the-evilenor.vercel.app/support"
    }
}
