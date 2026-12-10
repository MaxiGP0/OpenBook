package io.github.maxigp0.openbook.render.input

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.offsetInRotatedContent

/**
 * Five-point stylus calibration surface. Targets are drawn in view space but
 * samples use raw screen coordinates, so the resulting affine correction can
 * be applied anywhere in the page canvas.
 */
class StylusCalibrationView(context: Context) : View(context) {
    private val fractions = listOf(
        0.06f to 0.08f,
        0.36f to 0.08f,
        0.64f to 0.08f,
        0.94f to 0.08f,
        0.06f to 0.36f,
        0.36f to 0.36f,
        0.64f to 0.36f,
        0.94f to 0.36f,
        0.06f to 0.64f,
        0.36f to 0.64f,
        0.64f to 0.64f,
        0.94f to 0.64f,
        0.06f to 0.92f,
        0.36f to 0.92f,
        0.64f to 0.92f,
        0.94f to 0.92f
    )
    private val targets = ArrayList<Point>(16)
    private val raws = ArrayList<Point>(16)
    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = 0xFF2456A6.toInt()
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFD64545.toInt()
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF374151.toInt()
        textSize = 22f
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()

    var onFinished: ((StylusCalibrationFit) -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onProgress: ((Int, Int) -> Unit)? = null

    fun reset() {
        raws.clear()
        onProgress?.invoke(0, fractions.size)
        invalidate()
    }

    fun progress(): Int = raws.size

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return true
        if (raws.size >= fractions.size) return true
        val offset = offsetInRotatedContent()
        raws.add(Point(event.x + offset.x, event.y + offset.y))
        onProgress?.invoke(raws.size, fractions.size)
        invalidate()
        if (raws.size == fractions.size) {
            val fit = StylusCalibrationSolver.solve(targets, raws)
            if (fit == null) {
                raws.clear()
                invalidate()
                onError?.invoke("No se pudo calcular la calibración; repite los 16 puntos")
            } else {
                onFinished?.invoke(fit)
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFFFFFBF0.toInt())
        val offset = offsetInRotatedContent()
        targets.clear()
        for ((fx, fy) in fractions) {
            targets.add(Point(offset.x + width * fx, offset.y + height * fy))
        }
        val radius = minOf(width, height) * 0.035f
        for (index in targets.indices) {
            val x = width * fractions[index].first
            val y = height * fractions[index].second
            rect.set(x - radius, y - radius, x + radius, y + radius)
            canvas.drawCircle(x, y, radius, targetPaint)
            canvas.drawCircle(x, y, radius * 0.18f, targetPaint)
            canvas.drawText("${index + 1}", x, y + radius + 28f, textPaint)
        }
        for (raw in raws) {
            val x = raw.x - offset.x
            val y = raw.y - offset.y
            canvas.drawCircle(x, y, 10f, dotPaint)
        }
    }
}
