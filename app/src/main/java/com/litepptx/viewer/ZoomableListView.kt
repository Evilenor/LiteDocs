// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.widget.ListView
import android.widget.OverScroller
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * ListView with focal pinch-zoom, double-tap zoom and free panning.
 *
 * Zooming scales the visible pages about the pinch focus instead of about the top-left
 * corner, so the content under the fingers stays under the fingers. Horizontal panning is
 * a canvas translation clamped to the scaled content width. Vertical panning is delegated
 * to the list's own scroll, which keeps native fling physics, row recycling and the page
 * counter in sync, and always lets the user reach every page while zoomed.
 */
class ZoomableListView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = android.R.attr.listViewStyle
) : ListView(context, attrs, defStyle) {

    private var scale = 1f
    private var tx = 0f

    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var lastFocusX = 0f
    private var lastFocusY = 0f

    /** True from the moment this view takes over a gesture until the final up/cancel. */
    private var handlingGesture = false

    /** Multi-touch gestures never fling; only a one-finger pan does. */
    private var multiTouch = false

    /** Padding declared in XML; zoom temporarily adds bottom slack so the last page is reachable. */
    private var basePaddingBottom = Int.MIN_VALUE

    private var scrollRemainder = 0f
    private var velocityTracker: VelocityTracker? = null

    private var flingScroller: OverScroller? = null
    /** Last fling offset in scroll-content space; only deltas are applied to the list. */
    private var flingLastY = 0

    private val maxScale = 4f

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                zoomTo(scale * detector.scaleFactor, detector.focusX, detector.focusY)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                applyZoomPadding()
                clampTx()
                invalidate()
            }
        }
    )

    private val tapDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (isZoomed()) resetZoom() else zoomTo(2.5f, e.x, e.y)
                applyZoomPadding()
                invalidate()
                return true
            }
        }
    )

    fun isZoomed(): Boolean = scale > 1.001f

    fun resetZoom() {
        stopFling()
        scale = 1f
        tx = 0f
        scrollRemainder = 0f
        applyZoomPadding()
        invalidate()
    }

    /**
     * Zooms to [target], keeping the document point under ([focusX], [focusY]) fixed.
     * Horizontal focus is a canvas translation; vertical focus becomes a list scroll so
     * the scaled rows never leave gaps above or below the content.
     */
    private fun zoomTo(target: Float, focusX: Float, focusY: Float) {
        val newScale = target.coerceIn(1f, maxScale)
        if (abs(newScale - scale) < 0.0001f) return

        val oldScale = scale
        tx = focusX - (focusX - tx) * (newScale / oldScale)
        scale = newScale

        val scrollDelta = focusY * (1f / oldScale - 1f / newScale)
        if (abs(scrollDelta) >= 0.5f) scrollListBy(scrollDelta.roundToInt())

        if (!isZoomed()) {
            scale = 1f
            tx = 0f
        }
        clampTx()
        invalidate()
    }

    private fun clampTx() {
        tx = if (isZoomed()) tx.coerceIn(width * (1f - scale), 0f) else 0f
    }

    /**
     * At scale s the visible height is [height] / s, but the list's native scroll range only
     * accounts for [height]. A bottom padding of height * (s - 1) / s adds exactly the missing
     * slack so the end of the last page can be scrolled to while zoomed.
     */
    private fun applyZoomPadding() {
        if (basePaddingBottom == Int.MIN_VALUE) return
        val extra = if (isZoomed() && height > 0) {
            ((scale - 1f) / scale * height).roundToInt()
        } else {
            0
        }
        val target = basePaddingBottom + extra
        if (paddingBottom != target) {
            setPadding(paddingLeft, paddingTop, paddingRight, target)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (basePaddingBottom == Int.MIN_VALUE) basePaddingBottom = paddingBottom
        clampTx()
        applyZoomPadding()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (handlingGesture || isZoomed() || ev.pointerCount > 1) {
            handlingGesture = true
            return true
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stopFling()
                scrollRemainder = 0f
                multiTouch = false
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().also { it.addMovement(e) }
                lastTouchX = e.x
                lastTouchY = e.y
                lastFocusX = e.x
                lastFocusY = e.y
            }
            else -> velocityTracker?.addMovement(e)
        }

        val zoomedBefore = isZoomed()

        if (e.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            multiTouch = true
            // From now on the gesture belongs to this view, even if one finger is lifted again.
            handlingGesture = true
            if (!zoomedBefore) {
                // A second finger arrived while the list was tracking a normal scroll.
                cancelListGesture(e)
            }
            lastFocusX = focusX(e, e.actionIndex)
            lastFocusY = focusY(e, e.actionIndex)
        }

        scaleDetector.onTouchEvent(e)
        tapDetector.onTouchEvent(e)

        val zooming = scaleDetector.isInProgress
        val handled = handlingGesture || isZoomed() || zooming || e.pointerCount > 1

        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (handled) {
                if (e.pointerCount >= 2) {
                    // Two-finger drag (and pinch drift) pans the document as well.
                    val fx = focusX(e, -1)
                    val fy = focusY(e, -1)
                    panBy(fx - lastFocusX, fy - lastFocusY)
                    lastFocusX = fx
                    lastFocusY = fy
                } else if (!zooming) {
                    panBy(e.x - lastTouchX, e.y - lastTouchY)
                    lastTouchX = e.x
                    lastTouchY = e.y
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val lifted = e.actionIndex
                lastFocusX = focusX(e, lifted)
                lastFocusY = focusY(e, lifted)
                val remaining = firstActiveIndex(e, lifted)
                if (remaining >= 0) {
                    lastTouchX = e.getX(remaining)
                    lastTouchY = e.getY(remaining)
                }
            }

            MotionEvent.ACTION_UP -> {
                if (handled) {
                    maybeFling()
                    applyZoomPadding()
                }
                handlingGesture = false
                velocityTracker?.recycle()
                velocityTracker = null
            }

            MotionEvent.ACTION_CANCEL -> {
                stopFling()
                handlingGesture = false
                velocityTracker?.recycle()
                velocityTracker = null
                applyZoomPadding()
            }
        }

        if (handled) return true
        return super.onTouchEvent(e)
    }

    /** Horizontal pan in screen pixels plus vertical scroll, both bounded to the content. */
    private fun panBy(dx: Float, dy: Float) {
        if (!isZoomed()) return
        if (abs(dx) >= 0.01f) {
            tx += dx
            clampTx()
        }
        if (abs(dy) >= 0.01f) {
            // Content is scaled, so a finger of dy screen pixels scrolls dy / scale layout pixels.
            scrollRemainder -= dy / scale
            val whole = scrollRemainder.toInt()
            if (whole != 0) {
                scrollListBy(whole)
                scrollRemainder -= whole
            }
        }
        invalidate()
    }

    private fun maybeFling() {
        if (!isZoomed() || width <= 0 || multiTouch) return
        val vt = velocityTracker ?: return
        vt.computeCurrentVelocity(1000)
        val vx = vt.xVelocity
        val vy = vt.yVelocity
        if (abs(vx) < 120f && abs(vy) < 120f) return

        val minX = (width * (1f - scale)).toInt()
        val scroller = OverScroller(context)
        flingLastY = 0
        // The list scrolls down (scrollY grows) when the finger moves up, hence -vy.
        // Only the delta between frames is applied, so the absolute scroll position is
        // not needed and the list's own clamping handles the start and end of the document.
        scroller.fling(
            tx.toInt(), 0,
            vx.toInt(), (-vy / scale).toInt(),
            minX, 0, -1_000_000, 1_000_000
        )
        flingScroller = scroller
        postInvalidateOnAnimation()
    }

    override fun computeScroll() {
        val scroller = flingScroller
        if (scroller != null) {
            if (isZoomed() && scroller.computeScrollOffset()) {
                tx = scroller.currX.toFloat().coerceIn(width * (1f - scale), 0f)
                val dy = scroller.currY - flingLastY
                if (dy != 0) {
                    scrollListBy(dy)
                    flingLastY = scroller.currY
                }
                invalidate()
                postInvalidateOnAnimation()
                return
            }
            flingScroller = null
        }
        super.computeScroll()
    }

    private fun stopFling() {
        flingScroller?.abortAnimation()
        flingScroller = null
    }

    private fun cancelListGesture(e: MotionEvent) {
        val cancel = MotionEvent.obtain(
            e.downTime, e.eventTime, MotionEvent.ACTION_CANCEL, e.x, e.y, e.metaState
        )
        super.onTouchEvent(cancel)
        cancel.recycle()
    }

    /** Average position of all active pointers, skipping [skipIndex] when it is >= 0. */
    private fun focusX(e: MotionEvent, skipIndex: Int): Float {
        var sum = 0f
        var count = 0
        for (i in 0 until e.pointerCount) {
            if (i == skipIndex) continue
            sum += e.getX(i)
            count++
        }
        return if (count > 0) sum / count else e.x
    }

    private fun focusY(e: MotionEvent, skipIndex: Int): Float {
        var sum = 0f
        var count = 0
        for (i in 0 until e.pointerCount) {
            if (i == skipIndex) continue
            sum += e.getY(i)
            count++
        }
        return if (count > 0) sum / count else e.y
    }

    private fun firstActiveIndex(e: MotionEvent, skipIndex: Int): Int {
        for (i in 0 until e.pointerCount) {
            if (i != skipIndex) return i
        }
        return -1
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (isZoomed()) {
            canvas.save()
            canvas.translate(tx, 0f)
            canvas.scale(scale, scale)
            super.dispatchDraw(canvas)
            canvas.restore()
        } else {
            super.dispatchDraw(canvas)
        }
    }
}
