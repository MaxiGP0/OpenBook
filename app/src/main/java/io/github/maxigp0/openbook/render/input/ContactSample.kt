package io.github.maxigp0.openbook.render.input

import io.github.maxigp0.openbook.domain.model.ContactClass

data class ContactSample(
    val timestamp: Long,
    val action: PalmAction,
    val pointerId: Int,
    val order: Int,
    val size: Float,
    val major: Float,
    val minor: Float,
    val pressure: Float,
    val toolType: Int,
    val moved: Boolean,
    val surface: Surface,
    val contactClass: ContactClass,
    val decision: RoutingDecision,
    val palmFilterOn: Boolean
) {
    fun toCsv(): String = buildString(160) {
        append("INPUT,").append(timestamp).append(',')
        append(action.name).append(',')
        append(pointerId).append(',')
        append(order).append(',')
        append(String.format(java.util.Locale.US, "%.4f", size)).append(',')
        append(String.format(java.util.Locale.US, "%.4f", major)).append(',')
        append(String.format(java.util.Locale.US, "%.4f", minor)).append(',')
        append(String.format(java.util.Locale.US, "%.4f", pressure)).append(',')
        append(toolType).append(',')
        append(contactClass.name).append(',')
        append(decision.name).append(',')
        append(if (palmFilterOn) 1 else 0)
    }
}
