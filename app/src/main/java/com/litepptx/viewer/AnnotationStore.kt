// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Quotes/notes: text the reader marked inside a document, with an optional
 * personal note. Stored privately as JSON, modeled on [BookmarkStore].
 * A quote anchors to a block position in the office/book viewer.
 */
object AnnotationStore {

    class Entry(
        val uri: String,
        val name: String,
        val text: String,
        val note: String,
        val pos: Int, // 0-based block index in the document
        val time: Long,
        val color: Int = 0 // highlight colour index (0..3)
    )

    private const val KEY = "annotations"
    private const val MAX = 500

    fun load(ctx: Context): List<Entry> {
        val raw = prefs(ctx).getString(KEY, null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Entry(
                    o.optString("u"), o.optString("n"), o.optString("t"),
                    o.optString("nt"), o.optInt("p"), o.optLong("tm"), o.optInt("c", 0)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun forUri(ctx: Context, uri: String): List<Entry> = load(ctx).filter { it.uri == uri }

    /** Adds a quote; the same text at the same position replaces the old one. */
    fun add(ctx: Context, e: Entry) {
        save(ctx, listOf(e) + load(ctx).filterNot { it.uri == e.uri && it.pos == e.pos && it.text == e.text })
    }

    fun remove(ctx: Context, e: Entry) =
        save(ctx, load(ctx).filterNot { it.uri == e.uri && it.pos == e.pos && it.text == e.text && it.time == e.time })

    fun clear(ctx: Context) = prefs(ctx).edit().remove(KEY).apply()

    private fun save(ctx: Context, list: List<Entry>) {
        val a = JSONArray()
        list.take(MAX).forEach {
            a.put(
                JSONObject().put("u", it.uri).put("n", it.name).put("t", it.text)
                    .put("nt", it.note).put("p", it.pos).put("tm", it.time).put("c", it.color)
            )
        }
        prefs(ctx).edit().putString(KEY, a.toString()).apply()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("lite", Context.MODE_PRIVATE)
}
