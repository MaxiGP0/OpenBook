package io.github.maxigp0.openbook.render.input

import io.github.maxigp0.openbook.domain.model.ContactClass

sealed interface PalmState {
    data object Idle : PalmState
    data object Pending : PalmState
    data object Drawing : PalmState
    data object Navigating : PalmState
    data object Blocked : PalmState
}

enum class Surface { CHROME, CANVAS, LIBRARY }

enum class RoutingDecision { UI, CANVAS, DISCARD, NAVIGATE }

enum class PalmAction { DOWN, POINTER_DOWN, MOVE, POINTER_UP, UP, CANCEL }

data class PointerInput(
    val pointerId: Int,
    val order: Int,
    val size: Float,
    val major: Float,
    val minor: Float,
    val pressure: Float,
    val toolType: Int,
    val moved: Boolean
)

data class Classification(
    val decision: RoutingDecision,
    val contactClass: ContactClass,
    val ambiguous: Boolean
)

