package io.github.maxigp0.openbook.render.input

import android.view.MotionEvent
import io.github.maxigp0.openbook.domain.model.Tool

class GestureRouter(private val arbiter: PalmArbiter) {
    fun route(event: MotionEvent, tool: Tool = Tool.PEN): RoutingDecision =
        arbiter.onTouch(event, tool)

    fun reset() = arbiter.reset()
}
