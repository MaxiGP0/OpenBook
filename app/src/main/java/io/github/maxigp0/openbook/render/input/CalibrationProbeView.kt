package io.github.maxigp0.openbook.render.input

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.Rect

class CalibrationProbeView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 20f
    }
    private var last: ContactSample? = null

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount == 0) return true
        last = ContactSample(
            timestamp = event.eventTime,
            action = PalmAction.DOWN,
            pointerId = event.getPointerId(0),
            order = 0,
            size = event.getSize(0),
            major = event.getTouchMajor(0),
            minor = event.getTouchMinor(0),
            pressure = event.getPressure(0),
            toolType = event.getToolType(0),
            moved = false,
            surface = Surface.CANVAS,
            contactClass = io.github.maxigp0.openbook.domain.model.ContactClass.FINGER,
            decision = RoutingDecision.CANVAS,
            palmFilterOn = true
        )
        invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val sample = last ?: return
        var y = 32f
        for (line in listOf(
            "size ${sample.size}",
            "major ${sample.major} minor ${sample.minor}",
            "pressure ${sample.pressure} tool ${sample.toolType}"
        )) {
            canvas.drawText(line, 16f, y, paint)
            y += 28f
        }
    }
}

fun Rect.toAndroidRect(): android.graphics.Rect =
    android.graphics.Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
