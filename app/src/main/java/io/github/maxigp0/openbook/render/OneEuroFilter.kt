package io.github.maxigp0.openbook.render

import kotlin.math.PI
import kotlin.math.abs

/**
 * Adaptive low-pass filter for pointer input. At low speeds it removes panel
 * jitter; at high speeds it follows the pen almost immediately.
 */
class OneEuroFilter(
    private val minCutoff: Float = 4f,
    private val beta: Float = 0.02f,
    private val derivativeCutoff: Float = 1f
) {
    private var previous = Float.NaN
    private var previousDerivative = 0f
    private var previousTimeMs = Long.MIN_VALUE

    fun reset() {
        previous = Float.NaN
        previousDerivative = 0f
        previousTimeMs = Long.MIN_VALUE
    }

    fun filter(value: Float, timeMs: Long): Float {
        if (previous.isNaN() || previousTimeMs == Long.MIN_VALUE) {
            previous = value
            previousTimeMs = timeMs
            return value
        }
        val dt = ((timeMs - previousTimeMs).coerceAtLeast(1L)) / 1000f
        val derivative = (value - previous) / dt
        val derivativeAlpha = alpha(derivativeCutoff, dt)
        val smoothedDerivative =
            derivativeAlpha * derivative + (1f - derivativeAlpha) * previousDerivative
        val cutoff = minCutoff + beta * abs(smoothedDerivative)
        val valueAlpha = alpha(cutoff, dt)
        val filtered = valueAlpha * value + (1f - valueAlpha) * previous
        previous = filtered
        previousDerivative = smoothedDerivative
        previousTimeMs = timeMs
        return filtered
    }

    private fun alpha(cutoff: Float, dt: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoff.coerceAtLeast(0.001f))
        return dt / (dt + tau)
    }
}
