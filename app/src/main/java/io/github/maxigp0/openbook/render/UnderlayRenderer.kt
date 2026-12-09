package io.github.maxigp0.openbook.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import io.github.maxigp0.openbook.domain.model.PaperTemplate

class UnderlayRenderer {
    private val paperPaint = Paint()
    private val templatePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x336F8FB8
        strokeWidth = 1.2f
    }
    private val backgroundPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dest = RectF()

    fun drawBackground(
        canvas: Canvas,
        data: PageRenderData,
        width: Int,
        height: Int,
        scalePercent: Int
    ) {
        paperPaint.color = data.page.paperColor
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paperPaint)
        val background = data.background
        if (background != null) {
            dest.set(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawBitmap(background, null, dest, backgroundPaint)
        } else {
            drawTemplate(canvas, data.page.template, width, height, scalePercent)
        }
    }

    private fun drawTemplate(
        canvas: Canvas,
        template: PaperTemplate,
        width: Int,
        height: Int,
        scalePercent: Int
    ) {
        templatePaint.strokeWidth = 1.2f * scalePercent / 100f
        when (template) {
            PaperTemplate.PLAIN -> Unit
            PaperTemplate.RULED -> {
                val spacing = height * 0.05f
                var y = height * 0.08f
                while (y < height * 0.96f) {
                    canvas.drawLine(width * 0.08f, y, width * 0.92f, y, templatePaint)
                    y += spacing
                }
            }

            PaperTemplate.GRID -> {
                val spacing = width * 0.075f
                var x = width * 0.08f
                while (x < width * 0.92f) {
                    canvas.drawLine(x, height * 0.06f, x, height * 0.94f, templatePaint)
                    x += spacing
                }
                var y = height * 0.06f
                while (y < height * 0.94f) {
                    canvas.drawLine(width * 0.08f, y, width * 0.92f, y, templatePaint)
                    y += spacing
                }
            }
        }
    }
}
