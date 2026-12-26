// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Shared reading-options panel: theme segments, optional text size, brightness and
 * keep-screen-on. Changes preview live; Cancel restores the snapshot taken on open,
 * OK persists the brightness (theme/text/keep-awake persist live via callbacks).
 */
object ReaderPanel {

    fun show(
        activity: Activity,
        themeLabels: List<String>,
        selectedTheme: Int,
        textScalePercent: Int? = null,
        initialKeepAwake: Boolean,
        onTheme: (Int) -> Unit,
        onTextScalePercent: ((Int) -> Unit)? = null,
        onKeepAwake: (Boolean) -> Unit
    ) {
        val ctx: Context = activity
        val dp = ctx.resources.displayMetrics.density
        fun dpv(v: Float) = (v * dp).toInt()

        val initialBrightness = UiHelper.readerBrightness(ctx)
        val initialWindowBrightness = activity.window.attributes.screenBrightness
        var currentTheme = selectedTheme.coerceIn(0, themeLabels.lastIndex)
        val initialScalePercent = textScalePercent
        val scaleCallback = onTextScalePercent
        var themePct = initialScalePercent
        var keepAwakeNow = initialKeepAwake

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpv(20f), dpv(4f), dpv(20f), dpv(4f))
        }

        fun sectionLabel(text: String, topPadDp: Float = 14f): TextView = TextView(ctx).apply {
            this.text = text
            textSize = 12f
            setTextColor(ctx.resources.getColor(R.color.text_secondary))
            setPadding(0, dpv(topPadDp), 0, dpv(8f))
        }

        // ---- theme segments -------------------------------------------------------
        box.addView(sectionLabel(ctx.getString(R.string.reader_theme), 4f))
        val segViews = themeLabels.map { segButton(ctx, it) }
        fun paintSegments(selected: Int) {
            segViews.forEachIndexed { i, v ->
                val on = i == selected
                v.setBackgroundResource(if (on) R.drawable.bg_seg_on else R.drawable.bg_seg_off)
                v.setTextColor(if (on) Color.WHITE else 0xFFB4B9C4.toInt())
            }
        }
        paintSegments(currentTheme)
        val segRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            segViews.forEachIndexed { i, v ->
                v.setOnClickListener {
                    currentTheme = i
                    paintSegments(i)
                    onTheme(i)
                }
                addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
        }
        box.addView(segRow)

        // ---- text size (documents only) -------------------------------------------
        if (initialScalePercent != null && scaleCallback != null) {
            box.addView(sectionLabel(ctx.getString(R.string.reader_text_size)))
            val value = TextView(ctx).apply {
                gravity = Gravity.CENTER
                textSize = 15f
                minWidth = dpv(64f)
                text = "$themePct%"
            }
            fun step(delta: Int) {
                val next = ((themePct ?: 100) + delta).coerceIn(80, 160)
                if (next == themePct) return
                themePct = next
                value.text = "$next%"
                scaleCallback(next)
            }
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL or Gravity.CENTER_HORIZONTAL
                minimumHeight = dpv(48f)
            }
            row.addView(stepButton(ctx, "-").apply { setOnClickListener { step(-10) } })
            row.addView(value)
            row.addView(stepButton(ctx, "+").apply { setOnClickListener { step(10) } })
            box.addView(row)
        }

        // ---- brightness -------------------------------------------------------------
        box.addView(sectionLabel(ctx.getString(R.string.reader_brightness)))
        val brightValue = TextView(ctx).apply {
            textSize = 13f
            setTextColor(ctx.resources.getColor(R.color.text_secondary))
        }
        val brightRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
        }
        brightRow.addView(brightValue)
        box.addView(brightRow)
        val seek = SeekBar(ctx).apply {
            max = 100
            val start = if (initialBrightness >= 0f) {
                (((initialBrightness - 0.1f) / 0.9f) * 100f).roundToInt().coerceIn(0, 100)
            } else {
                85
            }
            progress = start
            brightValue.text = "${10 + (start * 90 / 100)}%"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                    brightValue.text = "${10 + (p * 90 / 100)}%"
                    if (fromUser) previewBrightness(activity, p)
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        }
        box.addView(seek)

        // ---- keep screen on ---------------------------------------------------------
        box.addView(sectionLabel(ctx.getString(R.string.menu_keep_awake)))
        val keepRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dpv(48f)
        }
        val keepLabel = TextView(ctx).apply {
            text = ctx.getString(R.string.menu_keep_awake)
            textSize = 15f
        }
        val keepSwitch = Switch(ctx).apply {
            isChecked = initialKeepAwake
            setOnCheckedChangeListener { _, on ->
                keepAwakeNow = on
                onKeepAwake(on)
            }
        }
        keepRow.addView(keepLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        keepRow.addView(keepSwitch)
        box.addView(keepRow)

        AlertDialog.Builder(activity)
            .setTitle(R.string.menu_reading_options)
            .setView(box)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                UiHelper.setReaderBrightness(ctx, 0.1f + seek.progress / 100f * 0.9f)
            }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                UiHelper.setReaderBrightness(ctx, initialBrightness)
                UiHelper.applyReaderBrightness(activity)
                val lp = activity.window.attributes
                lp.screenBrightness = initialWindowBrightness
                activity.window.attributes = lp
                if (currentTheme != selectedTheme) {
                    currentTheme = selectedTheme
                    paintSegments(selectedTheme)
                    onTheme(selectedTheme)
                }
                if (initialScalePercent != null && scaleCallback != null &&
                    themePct != initialScalePercent
                ) {
                    scaleCallback(initialScalePercent)
                }
                if (keepAwakeNow != initialKeepAwake) {
                    keepAwakeNow = initialKeepAwake
                    keepSwitch.isChecked = initialKeepAwake
                }
            }
            .show()
    }

    private fun previewBrightness(activity: Activity, progress: Int) {
        val lp = activity.window.attributes
        lp.screenBrightness = 0.1f + progress / 100f * 0.9f
        activity.window.attributes = lp
    }

    private fun segButton(ctx: Context, text: String): TextView {
        val dp = ctx.resources.displayMetrics.density
        return TextView(ctx).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 13f
            minimumHeight = (44 * dp).toInt()
            setPadding((6 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt(), (10 * dp).toInt())
            isClickable = true
            isFocusable = true
        }
    }

    private fun stepButton(ctx: Context, text: String): TextView {
        val dp = ctx.resources.displayMetrics.density
        val size = (48 * dp).toInt()
        return TextView(ctx).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 22f
            minWidth = size
            minHeight = size
            isClickable = true
            isFocusable = true
            val out = TypedValue()
            ctx.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, out, true)
            if (out.resourceId != 0) setBackgroundResource(out.resourceId)
        }
    }
}
