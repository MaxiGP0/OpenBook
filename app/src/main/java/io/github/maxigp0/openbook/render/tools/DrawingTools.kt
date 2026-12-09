package io.github.maxigp0.openbook.render.tools

import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.StrokeStyle

data class DrawingSession(
    val style: StrokeStyle,
    val points: MutableList<Point> = ArrayList()
) {
    fun add(point: Point) {
        points.add(point)
    }

    fun finish(): List<Point> = points.toList()
}

object DrawingTools {
    fun pen(color: Int = 0xFF1A1A24.toInt(), widthPt: Float = 2.2f): DrawingSession =
        DrawingSession(StrokeStyle(color, widthPt))

    fun highlighter(color: Int = 0x66F7D154, widthPt: Float = 14f): DrawingSession =
        DrawingSession(StrokeStyle.highlighter(color, widthPt))
}
