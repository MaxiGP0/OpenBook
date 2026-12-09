package io.github.maxigp0.openbook.render.tools

import io.github.maxigp0.openbook.domain.model.Rect
import io.github.maxigp0.openbook.domain.model.ShapeType

object InsertTools {
    data class ShapeDraft(val type: ShapeType, val rect: Rect)

    fun previewShape(type: ShapeType, startX: Float, startY: Float, endX: Float, endY: Float): ShapeDraft =
        ShapeDraft(type, Rect(minOf(startX, endX), minOf(startY, endY), maxOf(startX, endX), maxOf(startY, endY)))
}
