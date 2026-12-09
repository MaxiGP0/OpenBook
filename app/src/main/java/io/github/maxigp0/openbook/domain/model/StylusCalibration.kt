package io.github.maxigp0.openbook.domain.model

import kotlinx.serialization.Serializable

/**
 * Device-specific correction from raw touchscreen coordinates to screen
 * coordinates: x' = a*x + b*y + c, y' = d*x + e*y + f.
 */
@Serializable
data class StylusCalibration(
    val a: Float = 1f,
    val b: Float = 0f,
    val c: Float = 0f,
    val d: Float = 0f,
    val e: Float = 1f,
    val f: Float = 0f
) {
    fun map(point: Point): Point = Point(
        a * point.x + b * point.y + c,
        d * point.x + e * point.y + f
    )

    val isIdentity: Boolean
        get() = a == 1f && b == 0f && c == 0f && d == 0f && e == 1f && f == 0f

    companion object {
        val IDENTITY = StylusCalibration()
    }
}
