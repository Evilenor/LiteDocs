// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Layout and navigation settings for comics/manga. Choices preview live through
 * callbacks. Cancel and back/outside dismissal restore the opening snapshot.
 */
object ComicPanel {

    fun show(
        activity: Activity,
        selectedMode: Int,
        selectedDirection: Int,
        selectedDoublePage: Boolean,
        selectedFit: Int,
        onMode: (Int) -> Unit,
        onDirection: (Int) -> Unit,
        onDoublePage: (Boolean) -> Unit,
        onFit: (Int) -> Unit
    ) {
        val ctx: Context = activity
        val dp = ctx.resources.displayMetrics.density
        fun dpv(v: Float) = (v * dp).toInt()

        val initialMode = ComicLayout.sanitizeMode(selectedMode)
        val initialDirection = ComicLayout.sanitizeDirection(selectedDirection)
        val initialDouble = selectedDoublePage
        val initialFit = ComicLayout.sanitizeFit(selectedFit)
        var mode = initialMode
        var direction = initialDirection
        var doublePage = initialDouble
        var fit = initialFit

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpv(20f), dpv(2f), dpv(20f), dpv(8f))
        }

        fun sectionLabel(text: String, topPadDp: Float = 14f): TextView = TextView(ctx).apply {
            this.text = text
            textSize = 11.5f
            letterSpacing = 0.06f
            isAllCaps = true
            setTextColor(ctx.resources.getColor(R.color.text_secondary))
            setPadding(0, dpv(topPadDp), 0, dpv(8f))
        }

        fun segmentButton(text: String): TextView = TextView(ctx).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 13f
            minimumHeight = (44 * dp).toInt()
            setPadding(dpv(4f), dpv(10f), dpv(4f), dpv(10f))
            isClickable = true
            isFocusable = true
        }

        fun segmentRow(labels: List<String>): Pair<LinearLayout, List<TextView>> {
            val views = labels.map { segmentButton(it) }
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                views.forEach { view ->
                    addView(view, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }
            }
            return row to views
        }

        fun paint(views: List<TextView>, selected: Int, enabled: Boolean) {
            views.forEachIndexed { index, view ->
                val on = index == selected
                view.setBackgroundResource(if (on) R.drawable.bg_seg_on else R.drawable.bg_seg_off)
                view.setTextColor(if (on) Color.WHITE else 0xFFB4B9C4.toInt())
                view.isEnabled = enabled
                view.isClickable = enabled
                view.alpha = if (enabled) 1f else 0.38f
            }
        }
        var repaint: () -> Unit = {}

        // ---- reading mode ---------------------------------------------------------
        box.addView(sectionLabel(ctx.getString(R.string.comic_mode), 4f))
        val (modeRow, modeViews) = segmentRow(
            listOf(ctx.getString(R.string.comic_mode_paged), ctx.getString(R.string.comic_mode_webtoon))
        )
        modeViews.forEachIndexed { index, view ->
            view.setOnClickListener {
                if (mode != index) {
                    mode = index
                    repaint()
                    onMode(index)
                }
            }
        }
        box.addView(modeRow)

        // ---- reading direction ----------------------------------------------------
        box.addView(sectionLabel(ctx.getString(R.string.comic_direction)))
        val (directionRow, directionViews) = segmentRow(
            listOf(ctx.getString(R.string.comic_direction_ltr), ctx.getString(R.string.comic_direction_rtl))
        )
        directionViews.forEachIndexed { index, view ->
            view.setOnClickListener {
                if (mode == ComicLayout.MODE_PAGED && direction != index) {
                    direction = index
                    repaint()
                    onDirection(index)
                }
            }
        }
        box.addView(directionRow)

        // ---- single / double page -------------------------------------------------
        box.addView(sectionLabel(ctx.getString(R.string.comic_pages)))
        val (pageRow, pageViews) = segmentRow(
            listOf(ctx.getString(R.string.comic_pages_single), ctx.getString(R.string.comic_pages_double))
        )
        pageViews.forEachIndexed { index, view ->
            view.setOnClickListener {
                val wantDouble = index == 1
                if (mode == ComicLayout.MODE_PAGED && doublePage != wantDouble) {
                    doublePage = wantDouble
                    repaint()
                    onDoublePage(wantDouble)
                }
            }
        }
        box.addView(pageRow)

        // ---- page fit -------------------------------------------------------------
        box.addView(sectionLabel(ctx.getString(R.string.comic_fit)))
        val (fitRow, fitViews) = segmentRow(
            listOf(
                ctx.getString(R.string.comic_fit_page),
                ctx.getString(R.string.comic_fit_width),
                ctx.getString(R.string.comic_fit_height)
            )
        )
        fitViews.forEachIndexed { index, view ->
            view.setOnClickListener {
                if (mode == ComicLayout.MODE_PAGED && fit != index) {
                    fit = index
                    repaint()
                    onFit(index)
                }
            }
        }
        box.addView(fitRow)

        box.addView(
            TextView(ctx).apply {
                text = ctx.getString(R.string.comic_panel_hint)
                textSize = 12.5f
                setTextColor(ctx.resources.getColor(R.color.text_secondary))
                setLineSpacing(0f, 1.15f)
                setPadding(0, dpv(14f), 0, dpv(4f))
            }
        )

        fun paintNow() {
            val paged = mode == ComicLayout.MODE_PAGED
            paint(modeViews, mode, true)
            paint(directionViews, direction, paged)
            paint(pageViews, if (doublePage) 1 else 0, paged)
            paint(fitViews, fit, paged)
        }
        repaint = { paintNow() }
        paintNow()

        fun rollback() {
            if (mode != initialMode) {
                mode = initialMode
                paintNow()
                onMode(initialMode)
            }
            if (direction != initialDirection) {
                direction = initialDirection
                onDirection(initialDirection)
            }
            if (doublePage != initialDouble) {
                doublePage = initialDouble
                onDoublePage(initialDouble)
            }
            if (fit != initialFit) {
                fit = initialFit
                onFit(initialFit)
            }
        }

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            addView(box)
        }
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.comic_layout_title)
            .setView(scroll)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel) { _, _ -> rollback() }
            .setOnCancelListener { rollback() }
            .create()
        dialog.setCanceledOnTouchOutside(false)
        dialog.show()
    }
}
