package io.legado.app.ui.main.bookshelf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import io.legado.app.R
import io.legado.app.databinding.ViewBookshelfLayoutPickerBinding
import io.legado.app.lib.theme.accentColor

class BookshelfLayoutPicker(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {

    private val binding = ViewBookshelfLayoutPickerBinding.inflate(LayoutInflater.from(context), this)
    private val preview = LayoutPreview(context)
    private val modeIds = intArrayOf(
        R.id.list_regular, R.id.list_compact, R.id.grid_columns_2, R.id.grid_columns_3,
        R.id.grid_columns_4, R.id.grid_columns_5, R.id.grid_columns_6
    )
    private var listMode = 0
    private var gridMode = 3

    var onLayoutSelected: ((Int) -> Unit)? = null

    var selectedLayout: Int = 0
        set(value) {
            val mode = value.takeIf { it in modeIds.indices } ?: 0
            if (field == mode) return
            field = mode
            if (mode < 2) listMode = mode else gridMode = mode
            updateSelection()
            onLayoutSelected?.invoke(mode)
        }

    init {
        orientation = VERTICAL
        binding.previewHost.addView(preview, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        for (columns in 2..6) {
            binding.gridColumns.findViewById<MaterialButton>(modeIds[columns])
                .text = context.getString(R.string.bookshelf_layout_columns, columns)
        }
        updateSelection()
        binding.layoutFamily.addOnButtonCheckedListener { _, id, checked ->
            if (checked) selectedLayout = if (id == R.id.family_grid) gridMode else listMode
        }
        binding.listStyles.addOnButtonCheckedListener { _, id, checked ->
            if (checked) selectedLayout = modeIds.indexOf(id)
        }
        binding.gridColumns.addOnButtonCheckedListener { _, id, checked ->
            if (checked) selectedLayout = modeIds.indexOf(id)
        }
    }

    private fun updateSelection() = binding.run {
        val isGrid = selectedLayout >= 2
        layoutFamily.check(if (isGrid) R.id.family_grid else R.id.family_list)
        listStyles.isVisible = !isGrid
        gridColumns.isVisible = isGrid
        val variants = if (isGrid) gridColumns else listStyles
        variants.check(modeIds[selectedLayout])
        preview.mode = selectedLayout
        preview.invalidate()
    }

    fun updatePreviews(spacing: Int, bookName: Int, showUnread: Boolean) {
        preview.spacing = spacing
        preview.bookName = bookName
        preview.showUnread = showUnread
        preview.invalidate()
    }

    private class LayoutPreview(context: Context) : View(context) {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val density = resources.displayMetrics.density
        private val surface = ContextCompat.getColor(context, R.color.yejian_search_surface)
        private val ink = ContextCompat.getColor(context, R.color.secondaryText)
        private val blue = context.accentColor
        private val cover = ColorUtils.blendARGB(surface, ink, 0.28f)
        private val blueCover = ColorUtils.blendARGB(surface, blue, 0.38f)
        private val titleColor = ColorUtils.blendARGB(surface, ink, 0.52f)

        var mode = 0
        var spacing = 0
        var bookName = 0
        var showUnread = false

        override fun onDraw(canvas: Canvas) {
            paint.color = surface
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), dp(14f), dp(14f), paint)

            val contentWidth = (width - dp(24f)).coerceIn(0f, dp(208f))
            if (contentWidth == 0f) return
            val start = (width - contentWidth) / 2
            val end = start + contentWidth
            if (mode < 2) drawList(canvas, start, end) else drawGrid(canvas, start, end)
        }

        private fun drawList(canvas: Canvas, start: Float, end: Float) {
            val compact = mode == 1
            val rows = if (compact) 3 else 2
            val coverHeight = dp(if (compact) 11f else 19f)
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
            val cellWidth = ((end - start - (mode - 1) * gap) / mode).coerceAtMost(dp(29f))
            if (cellWidth <= 0f) return
            val coverHeight = (cellWidth * 1.5f).coerceAtMost(dp(33f))
            val titleHeight = if (bookName == 0) dp(4f) else 0f
            val top = (height - coverHeight - titleHeight) / 2
            val gridWidth = mode * cellWidth + (mode - 1) * gap
            val leftStart = (start + end - gridWidth) / 2
            repeat(mode) { index ->
                val left = leftStart + index * (cellWidth + gap)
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

        private fun dp(value: Float) = value * density
    }
}
