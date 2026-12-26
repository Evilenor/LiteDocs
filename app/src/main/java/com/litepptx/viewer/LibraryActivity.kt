// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.litepptx.viewer.books.EpubParser
import com.litepptx.viewer.books.Fb2Parser
import com.litepptx.viewer.books.MobiParser
import com.litepptx.viewer.office.BookMeta
import com.litepptx.viewer.office.OoxmlPackage
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.zip.ZipFile

/**
 * The book library: files found by scanning user-picked folders (Storage
 * Access Framework — no storage permission needed), with covers extracted by
 * the book parsers. Rows open in the office/comic/PDF viewers; long-press
 * sets reading status or a collection. Sorting and search are local.
 */
class LibraryActivity : Activity() {

    private lateinit var list: ListView
    private lateinit var tvEmpty: TextView
    private lateinit var emptyState: View
    private lateinit var btnEmptyAdd: View
    private lateinit var progressBar: ProgressBar
    private lateinit var etSearch: EditText

    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    @Volatile private var destroyed = false

    private var entries: List<LibraryStore.Entry> = emptyList()
    private var shown: List<LibraryStore.Entry> = emptyList()
    private var query: String = ""
    private var sortMode = 0 // 0 title, 1 author, 2 added, 3 format
    private var collectionFilter: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_library)
        UiHelper.applyInsets(findViewById(R.id.root))

        list = findViewById(R.id.listLibrary)
        tvEmpty = findViewById(R.id.tvEmpty)
        emptyState = findViewById(R.id.emptyState)
        btnEmptyAdd = findViewById(R.id.btnEmptyAdd)
        progressBar = findViewById(R.id.progressBar)
        etSearch = findViewById(R.id.etSearch)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<View>(R.id.btnMore).setOnClickListener { showMenu(it) }
        btnEmptyAdd.setOnClickListener { pickFolder() }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim()?.lowercase(Locale.ROOT) ?: ""
                refresh()
            }
        })

        list.setOnItemClickListener { _, _, pos, _ ->
            shown.getOrNull(pos)?.let { openEntry(it) }
        }
        list.setOnItemLongClickListener { _, _, pos, _ ->
            shown.getOrNull(pos)?.let { showEntryMenu(it) }
            true
        }
        reload()
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun onDestroy() {
        destroyed = true
        io.shutdownNow()
        super.onDestroy()
    }

    private fun reload() {
        entries = LibraryStore.load(this)
        refresh()
    }

    private fun refresh() {
        var all = entries
        if (collectionFilter.isNotEmpty()) all = all.filter { it.collection == collectionFilter }
        if (query.isNotEmpty()) {
            all = all.filter {
                it.title.lowercase(Locale.ROOT).contains(query) ||
                    it.author.lowercase(Locale.ROOT).contains(query) ||
                    it.name.lowercase(Locale.ROOT).contains(query)
            }
        }
        shown = when (sortMode) {
            1 -> all.sortedWith(compareBy({ it.author.lowercase(Locale.ROOT) }, { it.title.lowercase(Locale.ROOT) }))
            2 -> all.sortedByDescending { it.addedAt }
            3 -> all.sortedWith(compareBy({ it.ext }, { it.title.lowercase(Locale.ROOT) }))
            else -> all.sortedBy { it.title.lowercase(Locale.ROOT) }
        }
        emptyState.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
        btnEmptyAdd.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        tvEmpty.text = if (entries.isEmpty()) getString(R.string.library_empty)
        else getString(R.string.library_none_found)
        (list.adapter as? BookAdapter)?.notifyDataSetChanged()
            ?: run {
                list.adapter = BookAdapter()
            }
    }

    // ------------------------------------------------------------------ menu

    private fun showMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menuInflater.inflate(R.menu.library_menu, popup.menu)
        val gm = popup.menu
        gm.findItem(R.id.action_sort_title)?.isChecked = sortMode == 0
        gm.findItem(R.id.action_sort_author)?.isChecked = sortMode == 1
        gm.findItem(R.id.action_sort_added)?.isChecked = sortMode == 2
        gm.findItem(R.id.action_sort_format)?.isChecked = sortMode == 3
        gm.findItem(R.id.action_filter_collection)?.title =
            if (collectionFilter.isEmpty()) getString(R.string.library_filter_collection)
            else getString(R.string.library_filter_clear, collectionFilter)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_scan_folder -> { pickFolder(); true }
                R.id.action_rescan -> { rescan(); true }
                R.id.action_sort_title -> { sortMode = 0; refresh(); true }
                R.id.action_sort_author -> { sortMode = 1; refresh(); true }
                R.id.action_sort_added -> { sortMode = 2; refresh(); true }
                R.id.action_sort_format -> { sortMode = 3; refresh(); true }
                R.id.action_filter_collection -> { pickCollectionFilter(); true }
                else -> false
            }
        }
        popup.show()
    }

    private fun pickCollectionFilter() {
        val names = LibraryStore.collections(this)
        if (names.isEmpty()) {
            Toast.makeText(this, R.string.library_no_collections, Toast.LENGTH_SHORT).show()
            return
        }
        val labels = ArrayList<String>()
        labels.add(getString(R.string.library_all_collections))
        labels.addAll(names)
        AlertDialog.Builder(this)
            .setTitle(R.string.library_filter_collection)
            .setItems(labels.toTypedArray()) { _, which ->
                collectionFilter = if (which == 0) "" else labels[which]
                refresh()
            }
            .show()
    }

    private fun pickFolder() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try {
            startActivityForResult(i, REQ_TREE)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.library_scan_failed, Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_TREE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            LibraryStore.addTreeUri(this, uri.toString())
            rescan()
        }
    }

    // ------------------------------------------------------------------ scanning

    private data class Found(val uri: Uri, val name: String, val size: Long)

    private fun rescan() {
        val trees = LibraryStore.treeUris(this).mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
        if (trees.isEmpty()) {
            pickFolder()
            return
        }
        progressBar.visibility = View.VISIBLE
        emptyState.visibility = View.GONE
        io.execute {
            var added = 0
            for (tree in trees) {
                val found = ArrayList<Found>()
                try {
                    walk(this@LibraryActivity, tree, 0, found)
                } catch (_: Throwable) {
                }
                for (f in found.take(2000)) {
                    if (destroyed) break
                    if (LibraryStore.contains(this@LibraryActivity, f.uri.toString())) continue
                    val entry = buildEntry(f)
                    if (entry != null) {
                        LibraryStore.upsert(this@LibraryActivity, entry)
                        added++
                    }
                }
            }
            val n = added
            ui.post {
                if (destroyed) return@post
                progressBar.visibility = View.GONE
                reload()
                Toast.makeText(this, getString(R.string.library_scanned, n), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun walk(ctx: Activity, treeUri: Uri, depth: Int, out: MutableList<Found>) {
        if (depth > 3 || out.size >= 2000) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri, DocumentsContract.getTreeDocumentId(treeUri)
        )
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        ctx.contentResolver.query(children, projection, null, null, null)?.use { c ->
            val idIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nmIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mmIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val szIdx = c.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
            while (c.moveToNext()) {
                val docId = c.getString(idIdx) ?: continue
                val name = c.getString(nmIdx) ?: continue
                val mime = c.getString(mmIdx) ?: ""
                val size = if (c.isNull(szIdx)) 0L else c.getLong(szIdx)
                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    walk(ctx, uri, depth + 1, out)
                } else {
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val lower = name.lowercase(Locale.ROOT)
                    if (ext in BOOK_EXTS || lower.endsWith(".fb2.zip")) {
                        out.add(Found(uri, name, size))
                    }
                }
            }
        }
    }

    private fun buildEntry(f: Found): LibraryStore.Entry? {
        val ext = f.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val coverFile = File(cacheDir, "covers").apply { mkdirs() }
            .let { File(it, "cover-" + f.uri.toString().hashCode().toString(16) + ".img") }
        var title = f.name.substringBeforeLast('.')
        var author = ""
        var series = ""
        var coverPath = ""
        try {
            when {
                ext == "epub" -> {
                    val tmp = File(cacheDir, "scan-${System.nanoTime()}.epub")
                    contentResolver.openInputStream(f.uri)?.use { src ->
                        tmp.outputStream().use { dst -> src.copyTo(dst, 32 * 1024) }
                    } ?: return null
                    val pkg = OoxmlPackage(ZipFile(tmp), tmp)
                    try {
                        val m: BookMeta = EpubParser.meta(pkg, if (coverFile.exists()) null else coverFile)
                        title = m.title.ifEmpty { title }; author = m.author; series = m.series
                        coverPath = m.coverPath
                    } finally {
                        pkg.close()
                    }
                }
                ext == "fb2" -> {
                    contentResolver.openInputStream(f.uri)?.use { input ->
                        val m = Fb2Parser.meta(input, File(cacheDir, "fb2scan").apply { mkdirs() }, coverFile)
                        title = m.title.ifEmpty { title }; author = m.author; series = m.series
                        coverPath = m.coverPath
                    } ?: return null
                }
                f.name.lowercase(Locale.ROOT).endsWith(".fb2.zip") -> {
                    val tmp = File(cacheDir, "scan-${System.nanoTime()}.zip")
                    contentResolver.openInputStream(f.uri)?.use { src ->
                        tmp.outputStream().use { dst -> src.copyTo(dst, 32 * 1024) }
                    } ?: return null
                    try {
                        ZipFile(tmp).use { z ->
                            val e = z.entries().toList().firstOrNull {
                                it.name.lowercase(Locale.ROOT).endsWith(".fb2")
                            }
                            if (e != null) {
                                z.getInputStream(e).use { input ->
                                    val m = Fb2Parser.meta(input, File(cacheDir, "fb2scan").apply { mkdirs() }, coverFile)
                                    title = m.title.ifEmpty { title }; author = m.author; series = m.series
                                    coverPath = m.coverPath
                                }
                            }
                        }
                    } finally {
                        tmp.delete()
                    }
                }
                ext == "cbz" -> {
                    coverPath = excerptCover(f.uri, coverFile)
                }
                ext == "mobi" || ext == "prc" || ext == "azw" -> {
                    val tmp = File(cacheDir, "scan-${System.nanoTime()}.mobi")
                    contentResolver.openInputStream(f.uri)?.use { src ->
                        tmp.outputStream().use { dst -> src.copyTo(dst, 32 * 1024) }
                    } ?: return null
                    try {
                        if (tmp.length() <= MobiParser.MAX_INPUT_BYTES) {
                            val book = MobiParser.parse(tmp.readBytes())
                            title = book.title.ifEmpty { title }
                            author = book.author
                            val cover = book.coverBytes
                            if (cover != null && cover.isNotEmpty()) {
                                coverFile.outputStream().use { it.write(cover) }
                                coverPath = coverFile.absolutePath
                            }
                        }
                    } finally {
                        tmp.delete()
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return LibraryStore.Entry(
            f.uri.toString(), f.name, title, author, series, ext, coverPath,
            LibraryStore.STATUS_UNREAD, "", System.currentTimeMillis(), f.size
        )
    }

    /** First page image of the archive, used as the comic's cover. */
    private fun excerptCover(uri: Uri, dest: File): String {
        val tmp = File(cacheDir, "cbz-${System.nanoTime()}.cbz")
        try {
            contentResolver.openInputStream(uri)?.use { src ->
                tmp.outputStream().use { dst -> src.copyTo(dst, 32 * 1024) }
            } ?: return ""
            ZipFile(tmp).use { z ->
                val e = z.entries().toList()
                    .map { it.name }
                    .filter { it.substringAfterLast('.', "").lowercase(Locale.ROOT) in IMG_EXTS }
                    .minWithOrNull { a, b -> com.litepptx.viewer.books.BookXml.naturalCompare(a, b) }
                if (e != null) {
                    val bytes = z.getInputStream(z.getEntry(e))?.use { it.readBytes() }
                    if (bytes != null && bytes.isNotEmpty()) {
                        dest.outputStream().use { it.write(bytes) }
                        return dest.absolutePath
                    }
                }
            }
        } catch (_: Throwable) {
        } finally {
            tmp.delete()
        }
        return ""
    }

    // ------------------------------------------------------------------ open / edit

    private fun openEntry(e: LibraryStore.Entry) {
        val uri = Uri.parse(e.uri)
        val kind = com.litepptx.viewer.office.OfficeKind.fromName(e.name)
        try {
            when (kind) {
                com.litepptx.viewer.office.OfficeKind.COMIC ->
                    startActivity(Intent(this, ComicViewerActivity::class.java).apply {
                        action = Intent.ACTION_VIEW
                        setData(uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    })
                com.litepptx.viewer.office.OfficeKind.PDF ->
                    startActivity(Intent(this, PdfViewerActivity::class.java).apply {
                        action = Intent.ACTION_VIEW
                        setData(uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    })
                else ->
                    startActivity(Intent(this, OfficeViewerActivity::class.java).apply {
                        action = Intent.ACTION_VIEW
                        setData(uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    })
            }
            if (e.status == LibraryStore.STATUS_UNREAD) {
                LibraryStore.setStatus(this, e.uri, LibraryStore.STATUS_READING)
            }
        } catch (_: Exception) {
            Toast.makeText(this, R.string.error_loading, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showEntryMenu(e: LibraryStore.Entry) {
        val labels = arrayOf(
            getString(R.string.library_status_unread),
            getString(R.string.library_status_reading),
            getString(R.string.library_status_done),
            getString(R.string.library_edit_collection),
            getString(R.string.library_remove)
        )
        AlertDialog.Builder(this)
            .setTitle(e.title)
            .setItems(labels) { _, which ->
                when (which) {
                    0, 1, 2 -> {
                        LibraryStore.setStatus(this, e.uri, which)
                        reload()
                    }
                    3 -> editCollection(e)
                    4 -> {
                        LibraryStore.remove(this, e.uri)
                        reload()
                    }
                }
            }
            .show()
    }

    private fun editCollection(e: LibraryStore.Entry) {
        val input = EditText(this).apply {
            setText(e.collection)
            setSelection(text.length)
            hint = getString(R.string.library_collection_hint)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.library_edit_collection)
            .setView(input)
            .setPositiveButton(R.string.goto_go) { _, _ ->
                LibraryStore.setCollection(this, e.uri, input.text.toString().trim())
                reload()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ------------------------------------------------------------------ adapter

    private inner class BookAdapter : BaseAdapter() {
        private val inflater = LayoutInflater.from(this@LibraryActivity)

        override fun getCount(): Int = shown.size
        override fun getItem(position: Int): Any = shown[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: inflater.inflate(R.layout.item_book, parent, false)
            val e = shown[position]
            val tvTitle = v.findViewById<TextView>(R.id.tvTitle)
            val tvAuthor = v.findViewById<TextView>(R.id.tvAuthor)
            val tvMeta = v.findViewById<TextView>(R.id.tvMeta)
            val tvStatus = v.findViewById<TextView>(R.id.tvStatus)
            val ivCover = v.findViewById<ImageView>(R.id.ivCover)
            val pbBook = v.findViewById<ProgressBar>(R.id.pbBook)

            tvTitle.text = e.title.ifEmpty { e.name }
            tvAuthor.text = e.author.ifEmpty { e.series }
            val meta = buildString {
                append(e.ext.uppercase(Locale.ROOT))
                if (e.collection.isNotEmpty()) append(" · ").append(e.collection)
                val pct = readPercent(e.uri)
                if (pct > 0) append(" · ").append(pct).append("%")
            }
            tvMeta.text = meta
            val pctNow = readPercent(e.uri)
            if (pctNow > 0) {
                pbBook.progress = pctNow
                pbBook.visibility = View.VISIBLE
            } else {
                pbBook.visibility = View.GONE
            }
            tvStatus.text = getString(
                when (e.status) {
                    LibraryStore.STATUS_READING -> R.string.library_status_reading
                    LibraryStore.STATUS_DONE -> R.string.library_status_done
                    else -> R.string.library_status_unread
                }
            )
            ivCover.setImageDrawable(null)
            val cp = e.coverPath
            if (cp.isNotEmpty()) {
                io.execute {
                    val bmp = try {
                        val o = BitmapFactory.Options().apply {
                            inJustDecodeBounds = true
                        }
                        BitmapFactory.decodeFile(cp, o)
                        var s = 1
                        while (o.outWidth / (s * 2) >= 160 && o.outWidth / (s * 2) > 0 && s < 8) s *= 2
                        BitmapFactory.decodeFile(cp, BitmapFactory.Options().apply { inSampleSize = s })
                    } catch (_: Throwable) {
                        null
                    }
                    if (bmp != null) {
                        ui.post {
                            if (ivCover.tag == e.uri) ivCover.setImageBitmap(bmp)
                        }
                    }
                }
                ivCover.tag = e.uri
            }
            return v
        }
    }

    private fun readPercent(uri: String): Int {
        val r = RecentStore.find(this, uri) ?: return 0
        if (r.slides <= 0) return 0
        val last = r.last.coerceIn(0, r.slides - 1)
        return ((last + 1) * 100 / r.slides).coerceIn(0, 100)
    }

    companion object {
        const val REQ_TREE = 1101
        private val BOOK_EXTS = setOf(
            "epub", "fb2", "odt", "ott", "fodt", "cbz",
            "docx", "docm", "dotx", "xlsx", "xlsm", "xltx", "pptx", "pptm", "ppsx", "potx",
            "pdf", "txt", "md", "markdown", "rtf", "html", "htm", "xhtml",
            "mobi", "prc", "azw",
            "doc", "xls", "ppt", "csv"
        )
        private val IMG_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    }
}
