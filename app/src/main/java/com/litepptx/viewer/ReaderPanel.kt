// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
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
        initialKeepAwake: Boolean,
        onTheme: (Int) -> Unit,
        onKeepAwake: (Boolean) -> Unit,
        textScalePercent: Int? = null,
        fontIndex: Int = ReadingSettings.FONT_SYSTEM,
        lineSpacingPercent: Int = 100,
        marginIndex: Int = ReadingSettings.MARGIN_BALANCED,
        onTextScalePercent: ((Int) -> Unit)? = null,
        onFont: ((Int) -> Unit)? = null,
        onLineSpacingPercent: ((Int) -> Unit)? = null,
        onMargin: ((Int) -> Unit)? = null
    ) {
        val ctx: Context = activity
        val dp = ctx.resources.displayMetrics.density
        fun dpv(v: Float) = (v * dp).toInt()

        val initialBrightness = UiHelper.readerBrightness(ctx)
        val initialWindowBrightness = activity.window.attributes.screenBrightness
        var currentTheme = selectedTheme.coerceIn(0, themeLabels.lastIndex)
        val showText = textScalePercent != null && onTextScalePercent != null &&
            onFont != null && onLineSpacingPercent != null && onMargin != null
        val initialScalePercent = ReadingSettings.sanitizeTextPercent(textScalePercent ?: 100)
        val initialFont = ReadingSettings.sanitizeFont(fontIndex)
        val initialLinePercent = ReadingSettings.sanitizeLinePercent(lineSpacingPercent)
        val initialMargin = ReadingSettings.sanitizeMargin(marginIndex)
        val scaleCallback: (Int) -> Unit = onTextScalePercent ?: {}
        val fontCallback: (Int) -> Unit = onFont ?: {}
        val lineCallback: (Int) -> Unit = onLineSpacingPercent ?: {}
        val marginCallback: (Int) -> Unit = onMargin ?: {}
        var themePct = initialScalePercent
        var fontNow = initialFont
        var lineNow = initialLinePercent
        var marginNow = initialMargin
        var keepAwakeNow = initialKeepAwake
        var followSystemBrightness = initialBrightness < 0f

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpv(20f), dpv(2f), dpv(20f), dpv(8f))
        }

        fun sectionLabel(text: String, topPadDp: Float = 14f): TextView = TextView(ctx).apply {
            this.text = text
            textSize = 11.5f
            letterSpacing = 0.06f
            isAllCaps = true
            paintFlags = paintFlags or android.graphics.Paint.ANTI_ALIAS_FLAG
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
        if (showText) {
            box.addView(sectionLabel(ctx.getString(R.string.reader_text_size)))
            val value = TextView(ctx).apply {
                gravity = Gravity.CENTER
                textSize = 15f
                minWidth = dpv(64f)
                text = "$themePct%"
            }
            fun step(delta: Int) {
                val next = ReadingSettings.sanitizeTextPercent(themePct + delta)
                if (next == themePct) return
                themePct = next
                value.text = "$next%"
                scaleCallback(next)
            }
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dpv(48f)
            }
            val label = TextView(ctx).apply {
                text = ctx.getString(R.string.reader_text_size)
                textSize = 15f
            }
            row.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(stepButton(ctx, "-", R.string.reader_text_smaller).apply { setOnClickListener { step(-10) } })
            row.addView(value)
            row.addView(stepButton(ctx, "+", R.string.reader_text_larger).apply { setOnClickListener { step(10) } })
            box.addView(row)

            // ---- typeface ----------------------------------------------------------
            box.addView(sectionLabel(ctx.getString(R.string.reader_font)))
            val fontLabels = listOf(
                ctx.getString(R.string.reader_font_system),
                ctx.getString(R.string.reader_font_serif),
                ctx.getString(R.string.reader_font_mono)
            )
            val fontViews = fontLabels.map { segButton(ctx, it) }
            fun paintFonts(selected: Int) {
                fontViews.forEachIndexed { i, v ->
                    val on = i == selected
                    v.setBackgroundResource(if (on) R.drawable.bg_seg_on else R.drawable.bg_seg_off)
                    v.setTextColor(if (on) Color.WHITE else 0xFFB4B9C4.toInt())
                }
            }
            paintFonts(fontNow)
            val fontRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                fontViews.forEachIndexed { i, v ->
                    v.setOnClickListener {
                        if (fontNow != i) {
                            fontNow = i
                            paintFonts(i)
                            fontCallback(i)
                        }
                    }
                    addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }
            }
            box.addView(fontRow)

            // ---- line spacing ------------------------------------------------------
            box.addView(sectionLabel(ctx.getString(R.string.reader_line_spacing)))
            val lineValue = TextView(ctx).apply {
                gravity = Gravity.CENTER
                textSize = 15f
                minWidth = dpv(64f)
                text = "$lineNow%"
            }
            fun stepLine(delta: Int) {
                val next = ReadingSettings.sanitizeLinePercent(lineNow + delta)
                if (next == lineNow) return
                lineNow = next
                lineValue.text = "$next%"
                lineCallback(next)
            }
            val lineRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dpv(48f)
            }
            lineRow.addView(
                TextView(ctx).apply {
                    text = ctx.getString(R.string.reader_line_spacing)
                    textSize = 15f
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            lineRow.addView(
                stepButton(ctx, "-", R.string.reader_line_spacing_tighter).apply { setOnClickListener { stepLine(-5) } }
            )
            lineRow.addView(lineValue)
            lineRow.addView(
                stepButton(ctx, "+", R.string.reader_line_spacing_wider).apply { setOnClickListener { stepLine(5) } }
            )
            box.addView(lineRow)

            // ---- margins -----------------------------------------------------------
            box.addView(sectionLabel(ctx.getString(R.string.reader_margins)))
            val marginLabels = listOf(
                ctx.getString(R.string.reader_margin_compact),
                ctx.getString(R.string.reader_margin_balanced),
                ctx.getString(R.string.reader_margin_wide)
            )
            val marginViews = marginLabels.map { segButton(ctx, it) }
            fun paintMargins(selected: Int) {
                marginViews.forEachIndexed { i, v ->
                    val on = i == selected
                    v.setBackgroundResource(if (on) R.drawable.bg_seg_on else R.drawable.bg_seg_off)
                    v.setTextColor(if (on) Color.WHITE else 0xFFB4B9C4.toInt())
                }
            }
            paintMargins(marginNow)
            val marginRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                marginViews.forEachIndexed { i, v ->
                    v.setOnClickListener {
                        if (marginNow != i) {
                            marginNow = i
                            paintMargins(i)
                            marginCallback(i)
                        }
                    }
                    addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }
            }
            box.addView(marginRow)
        }

        // ---- brightness -------------------------------------------------------------
        val brightHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brightHeader.addView(
            sectionLabel(ctx.getString(R.string.reader_brightness)),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        val brightValue = TextView(ctx).apply {
            textSize = 13f
            setTextColor(ctx.resources.getColor(R.color.text_secondary))
            gravity = Gravity.END
        }
        brightHeader.addView(brightValue)
        box.addView(brightHeader)

        fun brightnessFor(progress: Int): Float = 0.1f + progress.coerceIn(0, 100) / 100f * 0.9f
        fun brightnessLabel(progress: Int): String = "${10 + progress.coerceIn(0, 100) * 90 / 100}%"
        fun previewBrightness(progress: Int) {
            val lp = activity.window.attributes
            lp.screenBrightness = if (followSystemBrightness) {
                android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            } else {
                brightnessFor(progress)
            }
            activity.window.attributes = lp
        }
        val seek = SeekBar(ctx).apply {
            max = 100
            val start = if (initialBrightness >= 0f) {
                (((initialBrightness - 0.1f) / 0.9f) * 100f).roundToInt().coerceIn(0, 100)
            } else {
                85
            }
            progress = start
            isEnabled = initialBrightness >= 0f
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                    if (followSystemBrightness) return
                    brightValue.text = brightnessLabel(p)
                    if (fromUser) previewBrightness(p)
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        }
        brightValue.text = if (followSystemBrightness) {
            ctx.getString(R.string.reader_brightness_system)
        } else {
            brightnessLabel(seek.progress)
        }
        box.addView(seek)
        val followBox = CheckBox(ctx).apply {
            text = ctx.getString(R.string.reader_follow_system)
            textSize = 14f
            isChecked = followSystemBrightness
            minimumHeight = dpv(48f)
            setOnCheckedChangeListener { _, checked ->
                followSystemBrightness = checked
                seek.isEnabled = !checked
                brightValue.text = if (checked) {
                    ctx.getString(R.string.reader_brightness_system)
                } else {
                    brightnessLabel(seek.progress)
                }
                previewBrightness(seek.progress)
            }
        }
        box.addView(followBox)

        // ---- keep screen on ---------------------------------------------------------
        val keepSwitch = Switch(ctx).apply {
            text = ctx.getString(R.string.menu_keep_awake)
            textSize = 15f
            isChecked = initialKeepAwake
            minimumHeight = dpv(52f)
            setOnCheckedChangeListener { _, on ->
                keepAwakeNow = on
                onKeepAwake(on)
            }
        }
        box.addView(keepSwitch)

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            addView(box)
        }

        fun rollback() {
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
            if (showText) {
                if (themePct != initialScalePercent) {
                    themePct = initialScalePercent
                    scaleCallback(initialScalePercent)
                }
                if (fontNow != initialFont) {
                    fontNow = initialFont
                    fontCallback(initialFont)
                }
                if (lineNow != initialLinePercent) {
                    lineNow = initialLinePercent
                    lineCallback(initialLinePercent)
                }
                if (marginNow != initialMargin) {
                    marginNow = initialMargin
                    marginCallback(initialMargin)
                }
            }
            if (keepAwakeNow != initialKeepAwake) {
                keepAwakeNow = initialKeepAwake
                keepSwitch.isChecked = initialKeepAwake
            }
        }

        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.menu_reading_options)
            .setView(scroll)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val brightness = if (followSystemBrightness) -1f else brightnessFor(seek.progress)
                UiHelper.setReaderBrightness(ctx, brightness)
                UiHelper.applyReaderBrightness(activity)
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> rollback() }
            .setOnCancelListener { rollback() }
            .create()
        dialog.setCanceledOnTouchOutside(false)
        dialog.show()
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

    private fun stepButton(ctx: Context, text: String, descriptionRes: Int): TextView {
        val dp = ctx.resources.displayMetrics.density
        val size = (48 * dp).toInt()
        return TextView(ctx).apply {
            this.text = text
            contentDescription = ctx.getString(descriptionRes)
            gravity = Gravity.CENTER
            textSize = 21f
            setTextColor(ctx.resources.getColor(R.color.white))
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
