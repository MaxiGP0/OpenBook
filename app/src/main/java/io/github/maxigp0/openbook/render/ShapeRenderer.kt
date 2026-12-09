package io.github.maxigp0.openbook.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.ShapeElement
import io.github.maxigp0.openbook.domain.model.ShapeType

class ShapeRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    fun draw(
        canvas: Canvas,
        element: ShapeElement,
        pageSize: PageSize,
        width: Int,
        height: Int,
        alpha: Int
    ) {
        val mapped = element.transform.map(element.rect)
        rect.set(
            mapped.left / pageSize.widthPt * width,
            mapped.top / pageSize.heightPt * height,
            mapped.right / pageSize.widthPt * width,
            mapped.bottom / pageSize.heightPt * height
        )
        paint.color = element.style.color
        paint.alpha = ((255 * alpha) / 255).coerceIn(0, 255)
        paint.strokeWidth = (element.style.widthPt / pageSize.widthPt * width).coerceAtLeast(0.75f)
        paint.style = if (element.style.fillColor != null) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        element.style.fillColor?.let { paint.color = it }
        when (element.shape) {
            ShapeType.LINE -> canvas.drawLine(rect.left, rect.top, rect.right, rect.bottom, paint)
            ShapeType.RECTANGLE -> canvas.drawRect(rect, paint)
            ShapeType.ELLIPSE -> canvas.drawOval(rect, paint)
            ShapeType.TRIANGLE -> {
                path.reset()
                path.moveTo(rect.centerX(), rect.top)
                path.lineTo(rect.right, rect.bottom)
                path.lineTo(rect.left, rect.bottom)
                path.close()
                canvas.drawPath(path, paint)
            }

            ShapeType.ARROW -> {
                canvas.drawLine(rect.left, rect.bottom, rect.right, rect.top, paint)
                val head = minOf(rect.width(), rect.height()) * 0.18f
                path.reset()
                path.moveTo(rect.right, rect.top)
                path.lineTo(rect.right - head, rect.top + head * 0.4f)
                path.moveTo(rect.right, rect.top)
                path.lineTo(rect.right - head * 0.4f, rect.top + head)
                canvas.drawPath(path, paint)
            }
        }
        paint.style = Paint.Style.STROKE
    }
}
