package io.legado.app.ui.main.bookshelf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import io.legado.app.R
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.utils.ColorUtils.isColorLight
import io.legado.app.utils.dpToPx

class BookshelfLayoutPicker(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {

    private val previews = listOf(
        R.string.layout_list,
        R.string.layout_list_compact,
        R.string.layout_grid2,
        R.string.layout_grid3,
        R.string.layout_grid4,
        R.string.layout_grid5,
        R.string.layout_grid6
    ).mapIndexed { layout, label ->
        LayoutPreview(context, layout).apply {
            contentDescription = context.getString(label)
            setOnClickListener { selectedLayout = layout }
        }
    }

    var onLayoutSelected: ((Int) -> Unit)? = null

    var selectedLayout: Int = 0
        set(value) {
            field = value.takeIf { it in previews.indices } ?: 0
            previews.forEachIndexed { index, preview -> preview.isChecked = index == field }
            onLayoutSelected?.invoke(field)
        }

    init {
        orientation = VERTICAL
        addPreviewRow(0..1)
        addPreviewRow(2..4)
        addPreviewRow(5..6)
        previews.first().isChecked = true
    }

    private fun addPreviewRow(modes: IntRange) {
        val row = LinearLayout(context)
        val gap = 8.dpToPx()
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            if (modes.first > 0) topMargin = gap
        })
        modes.forEach { mode ->
            row.addView(previews[mode], LayoutParams(0, 66.dpToPx(), 1f).apply {
                if (mode != modes.first) marginStart = gap
            })
        }
    }

    fun updatePreviews(spacing: Int, bookName: Int, showUnread: Boolean) {
        previews.forEach {
            it.spacing = spacing
            it.bookName = bookName
            it.showUnread = showUnread
            it.invalidate()
        }
    }

    private class LayoutPreview(context: Context, private val mode: Int) :
        AppCompatRadioButton(context) {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val density = resources.displayMetrics.density
        private val surface = ContextCompat.getColor(context, R.color.background_menu)
        private val outline = ContextCompat.getColor(context, R.color.divider)
        private val ink = ContextCompat.getColor(context, R.color.secondaryText)
        private val blue = context.accentColor
        private val selectedSurface = ColorUtils.blendARGB(surface, blue, 0.09f)
        private val cover = ColorUtils.blendARGB(surface, ink, 0.28f)
        private val blueCover = ColorUtils.blendARGB(surface, blue, 0.38f)
        private val titleColor = ColorUtils.blendARGB(surface, ink, 0.52f)
        private val checkColor = context.getPrimaryTextColor(isColorLight(blue))

        var spacing = 0
        var bookName = 0
        var showUnread = false

        init {
            buttonDrawable = null
            setPadding(0, 0, 0, 0)
            isFocusable = true
            background = null
        }

        override fun drawableStateChanged() {
            super.drawableStateChanged()
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val edge = dp(1f)
            val right = width.toFloat() - edge
            val bottom = height.toFloat() - edge
            val corner = dp(11f)
            paint.color = if (isChecked) selectedSurface else surface
            canvas.drawRoundRect(edge, edge, right, bottom, corner, corner, paint)
            paint.color = if (isChecked || isFocused) blue else outline
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(if (isChecked || isFocused) 2f else 1f)
            canvas.drawRoundRect(edge, edge, right, bottom, corner, corner, paint)
            paint.style = Paint.Style.FILL

            val start = dp(9f)
            val end = width - dp(if (mode < 2) 22f else 9f)
            if (end > start) {
                if (mode < 2) drawList(canvas, start, end) else drawGrid(canvas, start, end)
            }
            if (isChecked) drawCheck(canvas)
        }

        private fun drawList(canvas: Canvas, start: Float, end: Float) {
            val compact = mode == 1
            val rows = if (compact) 3 else 2
            val coverHeight = dp(if (compact) 12f else 20f)
            val gap = dp((if (compact) 3f else 4f) + spacing.coerceIn(0, 60) / 15f)
            val coverWidth = coverHeight * 0.72f
            val textStart = start + coverWidth + dp(6f)
            val top = (height - rows * coverHeight - (rows - 1) * gap) / 2
            repeat(rows) { index ->
                val y = top + index * (coverHeight + gap)
                drawCover(canvas, start, y, coverWidth, coverHeight, index == 0)
                val lineY = y + coverHeight * 0.32f
                val textWidth = (end - textStart).coerceAtLeast(0f)
                drawLine(canvas, textStart, lineY, textWidth * if (index == 0) 0.85f else 0.67f)
                if (!compact) drawLine(canvas, textStart, lineY + dp(6f), textWidth * 0.46f)
            }
        }

        private fun drawGrid(canvas: Canvas, start: Float, end: Float) {
            val gap = dp(2f + spacing.coerceIn(0, 60) / 24f)
            val cellWidth = (end - start - (mode - 1) * gap) / mode
            if (cellWidth <= 0f) return
            val coverHeight = (cellWidth * 1.5f).coerceAtMost(dp(33f))
            val titleHeight = if (bookName == 0) dp(4f) else 0f
            val top = ((height - coverHeight - titleHeight) / 2).coerceAtLeast(dp(19f))
            repeat(mode) { index ->
                val left = start + index * (cellWidth + gap)
                drawCover(canvas, left, top, cellWidth, coverHeight, index == 0)
                when (bookName) {
                    0 -> drawLine(canvas, left, top + coverHeight + dp(3f), cellWidth)
                    2 -> drawLine(canvas, left + cellWidth * 0.12f,
                        top + coverHeight - dp(3f), cellWidth * 0.76f)
                }
            }
        }

        private fun drawCover(
            canvas: Canvas, x: Float, y: Float, width: Float, height: Float, first: Boolean
        ) {
            paint.color = if (first) blueCover else cover
            canvas.drawRoundRect(x, y, x + width, y + height, dp(2f), dp(2f), paint)
            if (first && showUnread) {
                paint.color = blue
                canvas.drawCircle(x + width - dp(1f), y + dp(1f), dp(2f), paint)
            }
        }

        private fun drawLine(canvas: Canvas, x: Float, y: Float, length: Float) {
            paint.color = titleColor
            canvas.drawRoundRect(x, y, x + length, y + dp(1.8f), dp(1f), dp(1f), paint)
        }

        private fun drawCheck(canvas: Canvas) {
            val x = width - dp(11f)
            val y = dp(11f)
            paint.color = blue
            canvas.drawCircle(x, y, dp(6.5f), paint)
            paint.color = checkColor
            paint.strokeWidth = dp(1.35f)
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(x - dp(2.5f), y, x - dp(0.5f), y + dp(2f), paint)
            canvas.drawLine(x - dp(0.5f), y + dp(2f), x + dp(3f), y - dp(2f), paint)
        }

        private fun dp(value: Float) = value * density
    }
}
