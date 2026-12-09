package io.github.maxigp0.openbook.domain.model

import kotlinx.serialization.Serializable

/**
 * Device-specific correction from raw touchscreen coordinates to screen
 * coordinates. The first six terms are affine; the last six add quadratic
 * warping for panels whose error grows near an edge.
 *
 * x' = a*x + b*y + c + g*x² + h*x*y + i*y²
 * y' = d*x + e*y + f + j*x² + k*x*y + l*y²
 *
 * Older affine calibrations decode with the quadratic terms at zero.
 */
@Serializable
data class StylusCalibration(
    val a: Float = 1f,
    val b: Float = 0f,
    val c: Float = 0f,
    val d: Float = 0f,
    val e: Float = 1f,
    val f: Float = 0f,
    val g: Float = 0f,
    val h: Float = 0f,
    val i: Float = 0f,
    val j: Float = 0f,
    val k: Float = 0f,
    val l: Float = 0f
) {
    fun map(point: Point): Point {
        val x = point.x
        val y = point.y
        val x2 = x * x
        val xy = x * y
        val y2 = y * y
        return Point(
            a * x + b * y + c + g * x2 + h * xy + i * y2,
            d * x + e * y + f + j * x2 + k * xy + l * y2
        )
    }

    val isIdentity: Boolean
        get() = this == IDENTITY

    companion object {
        val IDENTITY = StylusCalibration()
    }
}
