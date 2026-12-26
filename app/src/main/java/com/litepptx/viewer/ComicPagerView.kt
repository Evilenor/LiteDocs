// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

/**
 * Full-screen paged manga surface. It supports one/two-page layouts, LTR/RTL
 * spreads, three fit modes, pinch zoom, double-tap zoom and panning. Pages are
 * decoded by [PageSource] and drawn directly with a reusable Paint, so no heavy
 * view hierarchy is created per page.
 */
class ComicPagerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface PageSource {
        fun cachedPage(index: Int): Bitmap?
        fun requestPage(index: Int, onReady: (Bitmap?) -> Unit)
    }

    interface Listener {
        fun onPageChanged(startPage: Int)
        fun onCenterTap() {}
    }

    var pageSource: PageSource? = null
    var listener: Listener? = null

    private var pageCount = 0
    var currentStart = 0
        private set
    private var rtl = false
    private var doublePage = false
    private var fitMode = ComicLayout.FIT_PAGE

    private var group = IntArray(0)
    private var slotPages = IntArray(0)
    private var leftPage = -1
    private var rightPage = -1
    private var leftBitmap: Bitmap? = null
    private var rightBitmap: Bitmap? = null
    private val failedPages = HashSet<Int>()

    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val messagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF9AA0A6.toInt()
        textSize = 14f * density
        textAlign = Paint.Align.CENTER
    }

    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var lastFocusX = 0f
    private var lastFocusY = 0f
    private var multiTouch = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoomTo(zoom * detector.scaleFactor, detector.focusX, detector.focusY)
                return true
            }
        }
    )

    private val tapDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                handleTap(e.x)
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (isZoomed()) resetZoom() else zoomTo(2.5f, e.x, e.y)
                return true
            }
        }
    )

    init {
        isClickable = true
        isFocusable = true
        tapDetector.setIsLongpressEnabled(false)
        @Suppress("DEPRECATION")
        scaleDetector.isQuickScaleEnabled = false
    }

    fun setContent(
        totalPages: Int,
        startPage: Int,
        directionRtl: Boolean,
        doublePageSpreads: Boolean,
        pageFit: Int
    ) {
        pageCount = totalPages.coerceAtLeast(0)
        rtl = directionRtl
        doublePage = doublePageSpreads
        fitMode = ComicLayout.sanitizeFit(pageFit)
        currentStart = if (pageCount == 0) {
            0
        } else {
            ComicLayout.groupFor(startPage, pageCount, doublePage).firstOrNull() ?: 0
        }
        zoom = 1f
        panX = 0f
        panY = 0f
        loadCurrentPages()
        invalidate()
    }

    fun clearContent() {
        pageCount = 0
        currentStart = 0
        group = IntArray(0)
        slotPages = IntArray(0)
        leftPage = -1
        rightPage = -1
        leftBitmap = null
        rightBitmap = null
        failedPages.clear()
        zoom = 1f
        panX = 0f
        panY = 0f
        invalidate()
    }

    fun goToPage(page: Int): Boolean {
        if (pageCount <= 0) return false
        val target = ComicLayout.groupFor(page, pageCount, doublePage).firstOrNull() ?: return false
        if (target == currentStart) return false
        currentStart = target
        zoom = 1f
        panX = 0f
        panY = 0f
        loadCurrentPages()
        invalidate()
        listener?.onPageChanged(target)
        return true
    }

    fun nextPage(): Boolean {
        val next = ComicLayout.nextPageStart(currentStart, pageCount, doublePage)
        return next >= 0 && goToPage(next)
    }

    fun previousPage(): Boolean {
        val previous = ComicLayout.previousPageStart(currentStart, pageCount, doublePage)
        return previous >= 0 && goToPage(previous)
    }

    fun isZoomed(): Boolean = zoom > 1.001f

    fun resetZoom() {
        if (zoom == 1f && panX == 0f && panY == 0f) return
        zoom = 1f
        panX = 0f
        panY = 0f
        invalidate()
    }

    private fun loadCurrentPages() {
        failedPages.clear()
        if (pageCount <= 0) {
            group = IntArray(0)
            slotPages = IntArray(0)
            leftPage = -1
            rightPage = -1
            leftBitmap = null
            rightBitmap = null
            return
        }
        group = ComicLayout.groupFor(currentStart, pageCount, doublePage)
        slotPages = if (group.size == 2) {
            ComicLayout.visualOrder(group, rtl)
        } else {
            group.copyOf()
        }
        val newLeft = slotPages.getOrNull(0) ?: -1
        val newRight = slotPages.getOrNull(1) ?: -1
        leftBitmap = if (newLeft >= 0) pageSource?.cachedPage(newLeft) else null
        rightBitmap = if (newRight >= 0) pageSource?.cachedPage(newRight) else null
        leftPage = newLeft
        rightPage = newRight
        ensureBitmap(leftPage)
        ensureBitmap(rightPage)
    }

    private fun ensureBitmap(page: Int) {
        if (page < 0) return
        if (page == leftPage && leftBitmap != null) return
        if (page == rightPage && rightBitmap != null) return
        val source = pageSource ?: return
        val cached = source.cachedPage(page)
        if (cached != null) {
            acceptBitmap(page, cached)
            return
        }
        source.requestPage(page) { bitmap ->
            if (bitmap == null) {
                if (page == leftPage || page == rightPage) {
                    failedPages.add(page)
                    invalidate()
                }
            } else {
                failedPages.remove(page)
                acceptBitmap(page, bitmap)
            }
        }
    }

    private fun acceptBitmap(page: Int, bitmap: Bitmap) {
        if (page != leftPage && page != rightPage) return
        if (page == leftPage) leftBitmap = bitmap
        if (page == rightPage) rightBitmap = bitmap
        invalidate()
    }

    private class PageLayout(val bitmap: Bitmap, val rect: RectF)

    private fun layoutEntries(): List<PageLayout> {
        if (width <= 0 || height <= 0 || slotPages.isEmpty()) return emptyList()
        val slots = slotPages.size.coerceAtMost(2)
        val gap = if (slots == 2) 2f * density else 0f
        val slotWidth = (width - gap * (slots - 1)) / slots
        val out = ArrayList<PageLayout>(slots)
        for (i in 0 until slots) {
            val bitmap = if (i == 0) leftBitmap else rightBitmap
            if (bitmap == null || bitmap.isRecycled) continue
            val scale = ComicLayout.fitScale(
                bitmap.width, bitmap.height, slotWidth, height.toFloat(), fitMode
            )
            val drawWidth = bitmap.width * scale
            val drawHeight = bitmap.height * scale
            val slotLeft = i * (slotWidth + gap)
            val left = slotLeft + (slotWidth - drawWidth) / 2f
            val top = (height - drawHeight) / 2f
            out.add(PageLayout(bitmap, RectF(left, top, left + drawWidth, top + drawHeight)))
        }
        return out
    }

    private fun baseBounds(): RectF? {
        val entries = layoutEntries()
        if (entries.isEmpty()) return null
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        for (entry in entries) {
            left = minOf(left, entry.rect.left)
            top = minOf(top, entry.rect.top)
            right = maxOf(right, entry.rect.right)
            bottom = maxOf(bottom, entry.rect.bottom)
        }
        return RectF(left, top, right, bottom)
    }

    private fun overflowsX(): Boolean {
        val bounds = baseBounds() ?: return false
        return bounds.width() * zoom > width + 0.5f
    }

    private fun overflowsY(): Boolean {
        val bounds = baseBounds() ?: return false
        return bounds.height() * zoom > height + 0.5f
    }

    private fun clampPan() {
        val bounds = baseBounds()
        if (bounds == null || width <= 0 || height <= 0) {
            panX = 0f
            panY = 0f
            return
        }
        val cx = width / 2f
        val cy = height / 2f
        val scaledLeft = cx + (bounds.left - cx) * zoom
        val scaledRight = cx + (bounds.right - cx) * zoom
        val scaledTop = cy + (bounds.top - cy) * zoom
        val scaledBottom = cy + (bounds.bottom - cy) * zoom
        panX = if (scaledRight - scaledLeft <= width + 0.5f) {
            0f
        } else {
            panX.coerceIn(width - scaledRight, -scaledLeft)
        }
        panY = if (scaledBottom - scaledTop <= height + 0.5f) {
            0f
        } else {
            panY.coerceIn(height - scaledBottom, -scaledTop)
        }
    }

    private fun zoomTo(target: Float, focusX: Float, focusY: Float) {
        val nextZoom = target.coerceIn(1f, 4f)
        if (abs(nextZoom - zoom) < 0.0001f) return
        val cx = width / 2f
        val cy = height / 2f
        val baseFocusX = cx + (focusX - cx - panX) / zoom
        val baseFocusY = cy + (focusY - cy - panY) / zoom
        zoom = nextZoom
        if (zoom <= 1.001f) {
            zoom = 1f
            panX = 0f
            panY = 0f
        } else {
            panX = focusX - cx - (baseFocusX - cx) * zoom
            panY = focusY - cy - (baseFocusY - cy) * zoom
        }
        clampPan()
        invalidate()
    }

    private fun panBy(dx: Float, dy: Float) {
        if (abs(dx) < 0.01f && abs(dy) < 0.01f) return
        panX += dx
        panY += dy
        clampPan()
        invalidate()
    }

    private fun handleTap(x: Float) {
        performClick()
        if (width <= 0) return
        when (ComicLayout.tapAction(x / width, rtl)) {
            ComicLayout.TAP_NEXT -> nextPage()
            ComicLayout.TAP_PREVIOUS -> previousPage()
            else -> listener?.onCenterTap()
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // The chrome can hide/show without interrupting a zoomed read; just keep
        // the same content inside the new viewport bounds.
        clampPan()
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (pageCount <= 0) return false
        scaleDetector.onTouchEvent(event)
        tapDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                lastFocusX = event.x
                lastFocusY = event.y
                multiTouch = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                multiTouch = true
                lastFocusX = focusX(event, -1)
                lastFocusY = focusY(event, -1)
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2) {
                    multiTouch = true
                    val fx = focusX(event, -1)
                    val fy = focusY(event, -1)
                    if (!scaleDetector.isInProgress) {
                        panBy(fx - lastFocusX, fy - lastFocusY)
                    }
                    lastFocusX = fx
                    lastFocusY = fy
                } else if (!scaleDetector.isInProgress) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    if (isZoomed()) {
                        panBy(dx, dy)
                    } else {
                        val totalDx = event.x - downX
                        val totalDy = event.y - downY
                        if (overflowsX() && abs(totalDx) >= abs(totalDy) && abs(totalDx) > touchSlop) {
                            panBy(dx, 0f)
                        } else if (overflowsY() && abs(totalDy) > abs(totalDx) && abs(totalDy) > touchSlop) {
                            panBy(0f, dy)
                        }
                    }
                    lastX = event.x
                    lastY = event.y
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val lifted = event.actionIndex
                lastFocusX = focusX(event, lifted)
                lastFocusY = focusY(event, lifted)
                val remaining = firstActiveIndex(event, lifted)
                if (remaining >= 0) {
                    lastX = event.getX(remaining)
                    lastY = event.getY(remaining)
                }
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (!multiTouch && !scaleDetector.isInProgress && !isZoomed() && !overflowsX()) {
                    if (abs(dx) > width * 0.16f && abs(dx) > abs(dy) * 1.2f) {
                        val forward = if (rtl) dx > 0 else dx < 0
                        if (forward) nextPage() else previousPage()
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {}
        }
        return true
    }

    private fun focusX(event: MotionEvent, skipIndex: Int): Float {
        var sum = 0f
        var count = 0
        for (i in 0 until event.pointerCount) {
            if (i == skipIndex) continue
            sum += event.getX(i)
            count++
        }
        return if (count > 0) sum / count else event.x
    }

    private fun focusY(event: MotionEvent, skipIndex: Int): Float {
        var sum = 0f
        var count = 0
        for (i in 0 until event.pointerCount) {
            if (i == skipIndex) continue
            sum += event.getY(i)
            count++
        }
        return if (count > 0) sum / count else event.y
    }

    private fun firstActiveIndex(event: MotionEvent, skipIndex: Int): Int {
        for (i in 0 until event.pointerCount) {
            if (i != skipIndex) return i
        }
        return -1
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val entries = layoutEntries()
        if (entries.isEmpty()) {
            val failed = when {
                leftPage >= 0 && failedPages.contains(leftPage) -> leftPage
                rightPage >= 0 && failedPages.contains(rightPage) -> rightPage
                else -> -1
            }
            if (failed >= 0) {
                canvas.drawText(
                    context.getString(R.string.comic_page_failed, failed + 1),
                    width / 2f,
                    height / 2f,
                    messagePaint
                )
            }
            return
        }
        val cx = width / 2f
        val cy = height / 2f
        for (entry in entries) {
            val rect = entry.rect
            val left = cx + (rect.left - cx) * zoom + panX
            val top = cy + (rect.top - cy) * zoom + panY
            val right = cx + (rect.right - cx) * zoom + panX
            val bottom = cy + (rect.bottom - cy) * zoom + panY
            canvas.drawBitmap(entry.bitmap, null, RectF(left, top, right, bottom), paint)
        }
    }
}
