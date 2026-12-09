package io.github.maxigp0.openbook.spike

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF

/**
 * Draws pen and highlighter strokes into page caches and into the live layer.
 * Paints and paths are reused: onDraw performs no per-frame object allocation
 * apart from what the platform does inside Path.
 */
class InkRenderer {
    private val penPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val highlighterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
    }

    private val path = Path()
    private val layerBounds = RectF()
    private val strokeBounds = RectF()

    fun drawStrokes(
        canvas: Canvas,
        strokes: List<Stroke>,
        width: Int,
        height: Int,
        alpha: Int
    ) {
        var index = 0
        while (index < strokes.size) {
            val stroke = strokes[index]
            if (stroke.style.kind == StrokeKind.HIGHLIGHTER) {
                layerBounds.setEmpty()
                var end = index
                while (end < strokes.size && strokes[end].style.kind == StrokeKind.HIGHLIGHTER) {
                    unionBounds(strokes[end], width, height, layerBounds)
                    end++
                }
                // saveLayer is only used for bounded highlighter batches.
                layerBounds.intersect(0f, 0f, width.toFloat(), height.toFloat())
                if (layerBounds.isEmpty) {
                    for (i in index until end) drawOne(canvas, strokes[i], width, height, alpha)
                } else {
                    val save = canvas.saveLayer(layerBounds, null)
                    for (i in index until end) drawOne(canvas, strokes[i], width, height, alpha)
                    canvas.restoreToCount(save)
                }
                index = end
            } else {
                drawOne(canvas, stroke, width, height, alpha)
                index++
            }
        }
    }

    fun drawSingle(canvas: Canvas, stroke: Stroke, width: Int, height: Int, alpha: Int) {
        drawOne(canvas, stroke, width, height, alpha)
    }

    fun drawLive(
        canvas: Canvas,
        points: List<StrokePoint>,
        style: StrokeStyle,
        width: Int,
        height: Int,
        alpha: Int
    ) {
        if (points.isEmpty() || width <= 0 || height <= 0) return
        val paint = if (style.kind == StrokeKind.HIGHLIGHTER) highlighterPaint else penPaint
        configurePaint(paint, style, width, height, alpha, points)
        buildPath(points, width, height, path)

        if (points.size == 1) {
            val paintColor = paint.color
            val paintAlpha = paint.alpha
            val fill = if (style.kind == StrokeKind.HIGHLIGHTER) highlighterPaint else penPaint
            fill.style = Paint.Style.FILL
            fill.color = paintColor
            fill.alpha = paintAlpha
            canvas.drawCircle(
                points[0].x * width,
                points[0].y * height,
                paint.strokeWidth / 2f,
                fill
            )
            fill.style = Paint.Style.STROKE
            return
        }

        if (style.kind == StrokeKind.HIGHLIGHTER) {
            path.computeBounds(strokeBounds, true)
            strokeBounds.inset(-paint.strokeWidth, -paint.strokeWidth)
            strokeBounds.intersect(0f, 0f, width.toFloat(), height.toFloat())
            if (!strokeBounds.isEmpty) {
                val save = canvas.saveLayer(strokeBounds, null)
                canvas.drawPath(path, paint)
                canvas.restoreToCount(save)
                return
            }
        }
        canvas.drawPath(path, paint)
    }

    private fun drawOne(canvas: Canvas, stroke: Stroke, width: Int, height: Int, alpha: Int) {
        if (stroke.points.isEmpty()) return
        val paint = if (stroke.style.kind == StrokeKind.HIGHLIGHTER) highlighterPaint else penPaint
        configurePaint(paint, stroke.style, width, height, alpha, stroke.points)
        buildPath(stroke.points, width, height, path)
        if (stroke.points.size == 1) {
            val paintColor = paint.color
            val paintAlpha = paint.alpha
            val fill = if (stroke.style.kind == StrokeKind.HIGHLIGHTER) highlighterPaint else penPaint
            fill.style = Paint.Style.FILL
            fill.color = paintColor
            fill.alpha = paintAlpha
            val px = stroke.points[0].x * width
            val py = stroke.points[0].y * height
            canvas.drawCircle(px, py, paint.strokeWidth / 2f, fill)
            fill.style = Paint.Style.STROKE
            return
        }
        if (stroke.style.kind == StrokeKind.HIGHLIGHTER) {
            unionBounds(stroke, width, height, strokeBounds)
            strokeBounds.inset(-paint.strokeWidth, -paint.strokeWidth)
            strokeBounds.intersect(0f, 0f, width.toFloat(), height.toFloat())
            if (!strokeBounds.isEmpty) {
                val save = canvas.saveLayer(strokeBounds, null)
                canvas.drawPath(path, paint)
                canvas.restoreToCount(save)
                return
            }
        }
        canvas.drawPath(path, paint)
    }

    private fun configurePaint(
        paint: Paint,
        style: StrokeStyle,
        width: Int,
        height: Int,
        alpha: Int,
        points: List<StrokePoint>
    ) {
        var pressureSum = 0f
        for (point in points) pressureSum += point.pressure.coerceIn(0.05f, 1f)
        val pressure = if (points.isEmpty()) 0.5f else pressureSum / points.size
        val pressureFactor = 0.65f + 0.7f * pressure
        paint.color = style.color
        paint.alpha = ((Color.alpha(style.color) * alpha) / 255).coerceIn(0, 255)
        paint.strokeWidth = (style.widthPt / 595f * width * pressureFactor).coerceAtLeast(0.75f)
    }

    private fun buildPath(points: List<StrokePoint>, width: Int, height: Int, out: Path) {
        out.reset()
        val w = width.toFloat()
        val h = height.toFloat()
        val first = points[0]
        out.moveTo(first.x * w, first.y * h)
        var index = 1
        while (index < points.size - 1) {
            val current = points[index]
            val next = points[index + 1]
            val midX = (current.x + next.x) * 0.5f * w
            val midY = (current.y + next.y) * 0.5f * h
            out.quadTo(current.x * w, current.y * h, midX, midY)
            index++
        }
        val last = points[points.size - 1]
        out.lineTo(last.x * w, last.y * h)
    }

    private fun unionBounds(stroke: Stroke, width: Int, height: Int, out: RectF) {
        val left = stroke.bounds.left * width
        val top = stroke.bounds.top * height
        val right = stroke.bounds.right * width
        val bottom = stroke.bounds.bottom * height
        if (out.isEmpty) out.set(left, top, right, bottom) else out.union(left, top, right, bottom)
    }
}
