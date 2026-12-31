package com.aerodrive.headunit

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.Space
import kotlin.math.roundToInt

// Pages of 3×3 cells that fill the view and snap one page per swipe.
class AppPagerView(
    context: Context,
    private val itemCount: Int,
    private val createCell: (index: Int, cellWidth: Int, cellHeight: Int) -> View,
    private val onPageChanged: (Int) -> Unit
) : HorizontalScrollView(context) {
    private val pages = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val pageCount = ((itemCount + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)
    private var page = 0
    private var startPage = 0
    private var flung = false

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        addView(pages, LayoutParams(-2, -1))
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        if (width > 0 && height > 0) post { build(width, height) }
    }

    private fun build(width: Int, height: Int) {
        pages.removeAllViews()
        repeat(pageCount) { pageIndex ->
            val grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            repeat(SIDE) { rowIndex ->
                val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                repeat(SIDE) { column ->
                    val index = pageIndex * PAGE_SIZE + rowIndex * SIDE + column
                    val cell = if (index < itemCount) createCell(index, width / SIDE, height / SIDE) else Space(context)
                    row.addView(cell, LinearLayout.LayoutParams(0, -1, 1f))
                }
                grid.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
            }
            pages.addView(grid, LinearLayout.LayoutParams(width, height))
        }
        post { scrollTo(page * width, 0) }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            startPage = page
            flung = false
        }
        return super.onInterceptTouchEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val handled = super.onTouchEvent(event)
        val action = event.actionMasked
        if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && !flung && width > 0) {
            showPage((scrollX.toFloat() / width).roundToInt())
        }
        return handled
    }

    override fun fling(velocityX: Int) {
        flung = true
        showPage(startPage + if (velocityX > 0) 1 else -1)
    }

    private fun showPage(target: Int) {
        page = target.coerceIn(0, pageCount - 1)
        smoothScrollTo(page * width, 0)
        onPageChanged(page)
    }

    companion object {
        private const val SIDE = 3
        const val PAGE_SIZE = SIDE * SIDE
    }
}
