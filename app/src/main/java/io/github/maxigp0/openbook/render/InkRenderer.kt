package io.github.maxigp0.openbook.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import io.github.maxigp0.openbook.domain.model.Blend
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.model.StrokeStyle

/**
 * Production ink renderer. All point mapping happens while building a single
 * reusable [Path]; no Point lists are allocated per frame. Highlighter batches
 * are drawn into a bounded layer and composited with MULTIPLY so they blend
 * with the page underneath without darkening each other. Live highlighter is a
 * single stroke, so it multiplies directly against the canvas.
 */
class InkRenderer(private val pathCache: StrokePathCache? = null) {
    private val penPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val highlighterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            blendMode = android.graphics.BlendMode.MULTIPLY
        } else {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        }
    }
    private val path = Path()

    fun clearPathCache() {
        pathCache?.clear()
    }

    /**
     * Draws strokes in visual order. When [allowMultiply] is false, highlighter
     * strokes are rendered translucently without a permanent multiply cache;
     * callers with an opaque backdrop use true to precompose them.
     */
    fun drawStrokes(
        canvas: Canvas,
        strokes: List<StrokeElement>,
        pageSize: PageSize,
        width: Int,
        height: Int,
        alpha: Int,
        allowMultiply: Boolean = true
    ) {
        var index = 0
        while (index < strokes.size) {
            val stroke = strokes[index]
            if (stroke.style.blend == Blend.MULTIPLY && allowMultiply) {
                drawOne(canvas, stroke, pageSize, width, height, alpha, highlighterPaint)
            } else {
                drawOne(canvas, stroke, pageSize, width, height, alpha, penPaint)
            }
            index++
        }
    }

    fun drawSingle(
        canvas: Canvas,
        stroke: StrokeElement,
        pageSize: PageSize,
        width: Int,
        height: Int,
        alpha: Int = 255
    ) {
        if (stroke.style.blend == Blend.MULTIPLY) return
        drawOne(canvas, stroke, pageSize, width, height, alpha, penPaint)
    }

    fun drawLive(
        canvas: Canvas,
        points: List<Point>,
        style: StrokeStyle,
        pageSize: PageSize,
        width: Int,
        height: Int,
        alpha: Int = 255,
        extension: Point? = null
    ) {
        if (points.isEmpty() || width <= 0 || height <= 0) return
        val multiply = style.blend == Blend.MULTIPLY
        val paint = if (multiply) highlighterPaint else penPaint
        configurePaint(paint, style, pageSize, width, alpha)
        buildPath(points, null, pageSize, width, height, extension = extension)
        if (points.size == 1) {
            drawDot(canvas, points[0], null, pageSize, width, height, paint)
            return
        }
        canvas.drawPath(path, paint)
    }

    private fun drawOne(
        canvas: Canvas,
        stroke: StrokeElement,
        pageSize: PageSize,
        width: Int,
        height: Int,
        alpha: Int,
        paint: Paint
    ) {
        if (stroke.points.isEmpty()) return
        configurePaint(paint, stroke.style, pageSize, width, alpha)
        if (stroke.points.size == 1) {
            drawDot(canvas, stroke.points[0], stroke.transform, pageSize, width, height, paint)
            return
        }
        val cached = pathCache?.get(stroke, pageSize, width, height) { target ->
            buildPath(stroke.points, stroke.transform, pageSize, width, height, target)
        }
        if (cached != null) {
            canvas.drawPath(cached, paint)
        } else {
            buildPath(stroke.points, stroke.transform, pageSize, width, height)
            canvas.drawPath(path, paint)
        }
    }

    private fun configurePaint(
        paint: Paint,
        style: StrokeStyle,
        pageSize: PageSize,
        width: Int,
        alpha: Int
    ) {
        paint.color = style.color
        paint.alpha = (style.alpha * alpha / 255).coerceIn(0, 255)
        paint.strokeWidth = (style.widthPt / pageSize.widthPt * width).coerceAtLeast(0.75f)
    }

    private fun drawDot(
        canvas: Canvas,
        point: Point,
        transform: io.github.maxigp0.openbook.domain.model.Transform?,
        pageSize: PageSize,
        width: Int,
        height: Int,
        paint: Paint
    ) {
        val mapped = transform?.map(point) ?: point
        val oldStyle = paint.style
        paint.style = Paint.Style.FILL
        canvas.drawCircle(
            mapped.x / pageSize.widthPt * width,
            mapped.y / pageSize.heightPt * height,
            paint.strokeWidth / 2f,
            paint
        )
        paint.style = oldStyle
    }

    private fun buildPath(
        points: List<Point>,
        transform: io.github.maxigp0.openbook.domain.model.Transform?,
        pageSize: PageSize,
        width: Int,
        height: Int,
        out: Path = path,
        extension: Point? = null
    ) {
        out.reset()
        if (points.isEmpty()) return
        fun px(point: Point): Float =
            (if (transform != null) {
                transform.a * point.x + transform.c * point.y + transform.tx
            } else {
                point.x
            }) / pageSize.widthPt * width

        fun py(point: Point): Float =
            (if (transform != null) {
                transform.b * point.x + transform.d * point.y + transform.ty
            } else {
                point.y
            }) / pageSize.heightPt * height

        out.moveTo(px(points[0]), py(points[0]))
        var index = 1
        while (index < points.size - 1) {
            val current = points[index]
            val next = points[index + 1]
            val cx = px(current)
            val cy = py(current)
            out.quadTo(cx, cy, (cx + px(next)) * 0.5f, (cy + py(next)) * 0.5f)
            index++
        }
        val last = points.last()
        out.lineTo(px(last), py(last))
        if (extension != null) out.lineTo(px(extension), py(extension))
    }
}
