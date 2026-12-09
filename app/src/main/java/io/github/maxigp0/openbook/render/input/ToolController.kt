package io.github.maxigp0.openbook.render.input

import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.domain.model.Tool

/**
 * Coordinates the active tool without mutating the document. Tool sessions
 * emit commands through the EditorController when wired in Phase 6.
 */
class ToolController {
    var tool: Tool = Tool.PEN
    var strokeStyle: StrokeStyle = StrokeStyle(0xFF1A1A24.toInt(), 2.2f)

    fun beginStroke(): Boolean = tool == Tool.PEN || tool == Tool.HIGHLIGHTER
}
