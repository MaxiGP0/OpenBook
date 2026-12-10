package io.github.maxigp0.openbook.render.input

import android.view.MotionEvent
import io.github.maxigp0.openbook.domain.model.Tool
import io.github.maxigp0.openbook.domain.policy.PalmPolicy

/**
 * Palm vs pen state machine. The pure [decide] method is used by tests and by
 * the MotionEvent adapter. A palm that arrives first does not block a later pen;
 * a palm that arrives during an active stroke is inert.
 */
class PalmArbiter(
    private val policy: PalmPolicy,
    private val surface: Surface,
    private val palmFilterEnabled: Boolean = true
) {
    private val classifier = PointerClassifier { policy }
    private var state: PalmState = PalmState.Idle
    private var activePointerId: Int = -1
    private var activeDecision: RoutingDecision = RoutingDecision.UI
    private var lastSample: ContactSample? = null
    private var lastDecision: RoutingDecision = RoutingDecision.UI

    fun decide(
        action: PalmAction,
        pointers: List<PointerInput>,
        tool: Tool = Tool.PEN
    ): RoutingDecision {
        val decision = when (surface) {
            Surface.CHROME, Surface.LIBRARY -> decideChrome(pointers)
            Surface.CANVAS -> decideCanvas(action, pointers, tool)
        }
        lastDecision = decision
        val primary = pointers.minByOrNull { it.size } ?: pointers.firstOrNull()
        if (primary != null) {
            lastSample = ContactSample(
                timestamp = System.currentTimeMillis(),
                action = action,
                pointerId = primary.pointerId,
                order = primary.order,
                size = primary.size,
                major = primary.major,
                minor = primary.minor,
                pressure = primary.pressure,
                toolType = primary.toolType,
                moved = primary.moved,
                surface = surface,
                contactClass = classifier.classify(primary, pointers.size).contactClass,
                decision = decision,
                palmFilterOn = palmFilterEnabled
            )
        }
        return decision
    }

    fun onTouch(event: MotionEvent, tool: Tool = Tool.PEN): RoutingDecision {
        val action = when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> PalmAction.DOWN
            MotionEvent.ACTION_POINTER_DOWN -> PalmAction.POINTER_DOWN
            MotionEvent.ACTION_MOVE -> PalmAction.MOVE
            MotionEvent.ACTION_POINTER_UP -> PalmAction.POINTER_UP
            MotionEvent.ACTION_UP -> PalmAction.UP
            MotionEvent.ACTION_CANCEL -> PalmAction.CANCEL
            else -> PalmAction.MOVE
        }
        val pointers = (0 until event.pointerCount).map { index ->
            PointerInput(
                pointerId = event.getPointerId(index),
                order = index,
                size = event.getSize(index),
                major = event.getTouchMajor(index),
                minor = event.getTouchMinor(index),
                pressure = event.getPressure(index),
                toolType = event.getToolType(index),
                moved = action == PalmAction.MOVE
            )
        }
        return decide(action, pointers, tool)
    }

    fun state(): PalmState = state

    fun sample(): ContactSample? = lastSample

    fun lastDecision(): RoutingDecision = lastDecision

    fun reset() {
        state = PalmState.Idle
        activePointerId = -1
        activeDecision = RoutingDecision.UI
    }

    private fun decideChrome(pointers: List<PointerInput>): RoutingDecision {
        if (!palmFilterEnabled || policy.gloveMode) return RoutingDecision.UI
        if (pointers.any { it.size >= policy.rejectThreshold }) {
            state = PalmState.Blocked
            return RoutingDecision.DISCARD
        }
        if (pointers.isNotEmpty()) state = PalmState.Pending
        return RoutingDecision.UI
    }

    private fun decideCanvas(
        action: PalmAction,
        pointers: List<PointerInput>,
        tool: Tool
    ): RoutingDecision {
        if (action == PalmAction.UP || action == PalmAction.CANCEL) {
            reset()
            return RoutingDecision.CANVAS
        }
        if (tool == Tool.HAND) {
            state = PalmState.Navigating
            return RoutingDecision.NAVIGATE
        }
        val stylus = pointers.firstOrNull {
            it.toolType == android.view.MotionEvent.TOOL_TYPE_STYLUS
        }
        if (stylus != null) {
            state = PalmState.Drawing
            activePointerId = stylus.pointerId
            return RoutingDecision.CANVAS
        }
        if (!palmFilterEnabled || policy.gloveMode) {
            if (pointers.size >= 2) {
                state = PalmState.Navigating
                return RoutingDecision.NAVIGATE
            }
            state = PalmState.Drawing
            return RoutingDecision.CANVAS
        }
        if (state == PalmState.Drawing && action == PalmAction.MOVE) {
            return RoutingDecision.CANVAS
        }
        if (action == PalmAction.POINTER_DOWN && state == PalmState.Drawing) {
            return RoutingDecision.CANVAS
        }
        if (pointers.isEmpty()) {
            reset()
            return RoutingDecision.CANVAS
        }

        val smallest = pointers.minByOrNull { it.size } ?: pointers.first()
        val smallestClass = classifier.classify(smallest, pointers.size)
        if (pointers.size >= 2) {
            val sorted = pointers.sortedBy { it.size }
            val first = sorted[0]
            val second = sorted[1]
            val similar = kotlin.math.abs(first.size - second.size) <= 0.05f
            if (similar && first.size > policy.acceptThreshold) {
                state = PalmState.Navigating
                return RoutingDecision.NAVIGATE
            }
            if (first.size <= policy.acceptThreshold && second.size >= policy.rejectThreshold) {
                state = PalmState.Drawing
                activePointerId = first.pointerId
                return RoutingDecision.CANVAS
            }
        }

        return when (smallestClass.decision) {
            RoutingDecision.DISCARD -> {
                state = PalmState.Blocked
                RoutingDecision.DISCARD
            }

            RoutingDecision.NAVIGATE -> {
                state = PalmState.Navigating
                RoutingDecision.NAVIGATE
            }

            else -> {
                state = PalmState.Drawing
                activePointerId = smallest.pointerId
                RoutingDecision.CANVAS
            }
        }
    }
}
