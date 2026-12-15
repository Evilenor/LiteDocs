// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.litepptx.viewer.office.OfficeKind

/**
 * All quotes/notes from every document in one list (the premium-style
 * "Quotes" section). Tap jumps back to the paragraph in its viewer;
 * long-press offers copy/delete.
 */
class QuotesActivity : Activity() {

    private lateinit var list: ListView
    private lateinit var tvEmpty: TextView
    private var quotes: List<AnnotationStore.Entry> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quotes)
        UiHelper.applyInsets(findViewById(R.id.root))
        list = findViewById(R.id.listQuotes)
        tvEmpty = findViewById(R.id.tvEmpty)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        list.setOnItemClickListener { _, _, pos, _ ->
            quotes.getOrNull(pos)?.let { openQuote(it) }
        }
        list.setOnItemLongClickListener { _, _, pos, _ ->
            quotes.getOrNull(pos)?.let { showQuoteMenu(it) }
            true
        }
    }

    override fun onResume() {
        super.onResume()
        quotes = AnnotationStore.load(this)
        tvEmpty.visibility = if (quotes.isEmpty()) View.VISIBLE else View.GONE
        list.adapter = QuoteAdapter()
    }

    private fun openQuote(q: AnnotationStore.Entry) {
        val uri = Uri.parse(q.uri)
        val kind = OfficeKind.fromName(q.name)
        val target: Class<*> = when (kind) {
            OfficeKind.COMIC -> ComicViewerActivity::class.java
            OfficeKind.PDF -> PdfViewerActivity::class.java
            else -> OfficeViewerActivity::class.java
        }
        try {
            startActivity(Intent(this, target).apply {
                action = Intent.ACTION_VIEW
                setData(uri)
                putExtra(OfficeViewerActivity.EXTRA_POS, q.pos)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: Exception) {
            Toast.makeText(this, R.string.error_loading, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showQuoteMenu(q: AnnotationStore.Entry) {
        val items = arrayOf(
            getString(R.string.quote_copy),
            getString(R.string.quote_delete)
        )
        AlertDialog.Builder(this)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("quote", q.text))
                        Toast.makeText(this, R.string.quote_copied, Toast.LENGTH_SHORT).show()
                    }
                    else -> {
                        AnnotationStore.remove(this, q)
                        quotes = AnnotationStore.load(this)
                        tvEmpty.visibility = if (quotes.isEmpty()) View.VISIBLE else View.GONE
                        list.adapter = QuoteAdapter()
                    }
                }
            }
            .show()
    }

    private inner class QuoteAdapter : BaseAdapter() {
        private val inflater = LayoutInflater.from(this@QuotesActivity)

        override fun getCount(): Int = quotes.size
        override fun getItem(position: Int): Any = quotes[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: inflater.inflate(R.layout.item_quote, parent, false)
            val q = quotes[position]
            v.findViewById<TextView>(R.id.tvQuote).text = q.text
            val noteTv = v.findViewById<TextView>(R.id.tvNote)
            if (q.note.isEmpty()) {
                noteTv.visibility = View.GONE
            } else {
                noteTv.visibility = View.VISIBLE
                noteTv.text = q.note
            }
            v.findViewById<TextView>(R.id.tvSource).text =
                getString(R.string.quote_source, q.name, q.pos + 1)
            return v
        }
    }
}
