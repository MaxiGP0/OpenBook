package io.github.maxigp0.openbook.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.Selection

class SelectionOverlay {
    private val boundsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF1D4ED8.toInt()
        strokeWidth = 2f
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF1D4ED8.toInt()
    }
    private val rect = RectF()

    fun draw(
        canvas: Canvas,
        selection: Selection,
        pageRect: RectF,
        pageSize: PageSize
    ) {
        val bounds = selection.transformedBounds() ?: return
        rect.set(
            pageRect.left + bounds.left / pageSize.widthPt * pageRect.width(),
            pageRect.top + bounds.top / pageSize.heightPt * pageRect.height(),
            pageRect.left + bounds.right / pageSize.widthPt * pageRect.width(),
            pageRect.top + bounds.bottom / pageSize.heightPt * pageRect.height()
        )
        canvas.drawRect(rect, boundsPaint)
        val handle = 6f
        for (x in floatArrayOf(rect.left, rect.centerX(), rect.right)) {
            for (y in floatArrayOf(rect.top, rect.centerY(), rect.bottom)) {
                canvas.drawCircle(x, y, handle, handlePaint)
            }
        }
    }
}
