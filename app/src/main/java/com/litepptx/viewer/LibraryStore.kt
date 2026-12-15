// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * The book library: files the user added (by scanning a folder), with the
 * metadata their parsers extracted. Reading progress itself stays in
 * [RecentStore]; here we keep only identity, cover, status and collection.
 * Stored privately as JSON, modeled on [BookmarkStore].
 */
object LibraryStore {

    const val STATUS_UNREAD = 0
    const val STATUS_READING = 1
    const val STATUS_DONE = 2

    class Entry(
        val uri: String,
        val name: String,
        var title: String,
        var author: String,
        var series: String,
        val ext: String,
        var coverPath: String,
        var status: Int = STATUS_UNREAD,
        var collection: String = "",
        val addedAt: Long = System.currentTimeMillis(),
        val size: Long = 0L
    )

    private const val KEY = "library"
    private const val MAX = 5000

    fun load(ctx: Context): List<Entry> {
        val raw = prefs(ctx).getString(KEY, null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Entry(
                    o.optString("u"), o.optString("n"), o.optString("t", o.optString("n")),
                    o.optString("a"), o.optString("se"), o.optString("x"),
                    o.optString("cv"), o.optInt("st", STATUS_UNREAD),
                    o.optString("co"), o.optLong("ad"), o.optLong("sz")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun find(ctx: Context, uri: String): Entry? = load(ctx).firstOrNull { it.uri == uri }

    fun contains(ctx: Context, uri: String): Boolean = find(ctx, uri) != null

    /** Insert or refresh an entry (keeps status/collection if it already exists). */
    fun upsert(ctx: Context, e: Entry) {
        val all = load(ctx).toMutableList()
        val idx = all.indexOfFirst { it.uri == e.uri }
        if (idx >= 0) {
            val old = all[idx]
            old.title = e.title.ifEmpty { old.title }
            old.author = e.author.ifEmpty { old.author }
            old.series = e.series.ifEmpty { old.series }
            old.coverPath = e.coverPath.ifEmpty { old.coverPath }
            all[idx] = old
        } else {
            all.add(e)
        }
        save(ctx, all)
    }

    fun setStatus(ctx: Context, uri: String, status: Int) {
        val e = find(ctx, uri) ?: return
        e.status = status
        save(ctx, load(ctx).map { if (it.uri == uri) e else it })
    }

    fun setCollection(ctx: Context, uri: String, collection: String) {
        val e = find(ctx, uri) ?: return
        e.collection = collection
        save(ctx, load(ctx).map { if (it.uri == uri) e else it })
    }

    fun remove(ctx: Context, uri: String) = save(ctx, load(ctx).filterNot { it.uri == uri })

    fun collections(ctx: Context): List<String> =
        load(ctx).map { it.collection }.filter { it.isNotEmpty() }.distinct().sorted()

    /** Folder grants the user picked for scanning (persisted SAF tree URIs). */
    fun treeUris(ctx: Context): List<String> {
        val raw = prefs(ctx).getString("library_trees", null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addTreeUri(ctx: Context, uri: String) {
        val all = (treeUris(ctx) + uri).distinct()
        prefs(ctx).edit().putString("library_trees", JSONArray(all).toString()).apply()
    }

    private fun save(ctx: Context, list: List<Entry>) {
        val a = JSONArray()
        list.take(MAX).forEach {
            a.put(
                JSONObject().put("u", it.uri).put("n", it.name).put("t", it.title)
                    .put("a", it.author).put("se", it.series).put("x", it.ext)
                    .put("cv", it.coverPath).put("st", it.status).put("co", it.collection)
                    .put("ad", it.addedAt).put("sz", it.size)
            )
        }
        prefs(ctx).edit().putString(KEY, a.toString()).apply()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("lite", Context.MODE_PRIVATE)
}
