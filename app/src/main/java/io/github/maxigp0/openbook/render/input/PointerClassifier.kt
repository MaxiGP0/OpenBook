package io.github.maxigp0.openbook.render.input

import android.view.MotionEvent
import io.github.maxigp0.openbook.domain.model.ContactClass
import io.github.maxigp0.openbook.domain.policy.PalmDecision
import io.github.maxigp0.openbook.domain.policy.PalmPolicy

class PointerClassifier(private val policy: () -> PalmPolicy = { PalmPolicy() }) {
    fun classify(input: PointerInput, pointerCount: Int): Classification {
        if (input.toolType == MotionEvent.TOOL_TYPE_STYLUS) {
            return Classification(
                decision = RoutingDecision.CANVAS,
                contactClass = ContactClass.PEN_TIP,
                ambiguous = false
            )
        }
        val current = policy()
        val decision = current.decide(input.size)
        val contactClass = when (decision) {
            PalmDecision.PEN -> ContactClass.PEN_TIP
            PalmDecision.AMBIGUOUS -> ContactClass.FINGER
            PalmDecision.PALM -> if (input.major > input.minor * 1.8f) {
                ContactClass.PALM_EDGE
            } else {
                ContactClass.PALM
            }
            PalmDecision.GLOVE -> ContactClass.FINGER
        }
        val routing = when (decision) {
            PalmDecision.PALM -> RoutingDecision.DISCARD
            PalmDecision.PEN, PalmDecision.GLOVE -> RoutingDecision.CANVAS
            PalmDecision.AMBIGUOUS -> RoutingDecision.CANVAS
        }
        return Classification(
            decision = if (pointerCount >= 2 && routing == RoutingDecision.CANVAS &&
                input.moved && input.size > current.acceptThreshold
            ) {
                RoutingDecision.NAVIGATE
            } else {
                routing
            },
            contactClass = contactClass,
            ambiguous = decision == PalmDecision.AMBIGUOUS
        )
    }
}
