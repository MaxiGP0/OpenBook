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
    val l: Float = 0f,
    /** Raw screen points, 3×3 row-major, encoded as x,y pairs. */
    val gridRaw: List<Float> = emptyList(),
    /** Target screen points, 3×3 row-major, encoded as x,y pairs. */
    val gridTarget: List<Float> = emptyList(),
    /** Android Configuration orientation used when calibrated (1=portrait, 2=landscape). */
    val orientation: Int = 1,
    /**
     * Coordinate space of [gridRaw] and the polynomial terms. 0 is the legacy
     * screen space; 1 is the app content space after the display shell rotates
     * the UI 90 degrees.
     */
    val coordinateSpace: Int = 0
) {
    fun map(point: Point): Point {
        mapGrid(point)?.let { return it }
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

    /**
     * Rewrites a calibration captured in display screen coordinates into the
     * rotated app content space. The shell maps content (x, y) to display
     * (y, contentHeight - x); this applies the inverse to every grid point.
     */
    fun migratedToContentSpace(contentHeightPx: Float): StylusCalibration? {
        if (coordinateSpace == CONTENT_SPACE) return this
        if (gridRaw.size < 8 || gridRaw.size != gridTarget.size || gridRaw.size % 2 != 0) {
            return null
        }
        fun migrate(values: List<Float>): List<Float> {
            val out = ArrayList<Float>(values.size)
            var index = 0
            while (index + 1 < values.size) {
                val screenX = values[index]
                val screenY = values[index + 1]
                out.add(contentHeightPx - screenY)
                out.add(screenX)
                index += 2
            }
            return out
        }
        return copy(
            gridRaw = migrate(gridRaw),
            gridTarget = migrate(gridTarget),
            coordinateSpace = CONTENT_SPACE
        )
    }

    private fun mapGrid(point: Point): Point? {
        val pointCount = gridRaw.size / 2
        if (pointCount < 4 || gridRaw.size != gridTarget.size || gridRaw.size % 2 != 0) return null
        val columns = kotlin.math.sqrt(pointCount.toFloat()).toInt()
        if (columns * columns != pointCount || columns < 2) return null
        var best: Point? = null
        var bestDistance = Float.MAX_VALUE
        for (row in 0 until columns - 1) {
            for (column in 0 until columns - 1) {
                val i00 = (row * columns + column) * 2
                val i10 = (row * columns + column + 1) * 2
                val i01 = ((row + 1) * columns + column) * 2
                val i11 = ((row + 1) * columns + column + 1) * 2
                val q00 = gridRaw[i00] to gridRaw[i00 + 1]
                val q10 = gridRaw[i10] to gridRaw[i10 + 1]
                val q01 = gridRaw[i01] to gridRaw[i01 + 1]
                val q11 = gridRaw[i11] to gridRaw[i11 + 1]
                val uv = inverseBilinear(point, q00, q10, q01, q11) ?: continue
                val u = uv.first
                val v = uv.second
                val inside = u in -0.03f..1.03f && v in -0.03f..1.03f
                val clampedU = u.coerceIn(0f, 1f)
                val clampedV = v.coerceIn(0f, 1f)
                val distance = if (inside) 0f else {
                    (u - clampedU) * (u - clampedU) + (v - clampedV) * (v - clampedV)
                }
                if (inside || distance < bestDistance) {
                    val t00 = gridTarget[i00] to gridTarget[i00 + 1]
                    val t10 = gridTarget[i10] to gridTarget[i10 + 1]
                    val t01 = gridTarget[i01] to gridTarget[i01 + 1]
                    val t11 = gridTarget[i11] to gridTarget[i11 + 1]
                    val mapped = bilinear(t00, t10, t01, t11, clampedU, clampedV)
                    best = mapped
                    bestDistance = distance
                    if (inside) return mapped
                }
            }
        }
        return best
    }

    private fun inverseBilinear(
        point: Point,
        q00: Pair<Float, Float>,
        q10: Pair<Float, Float>,
        q01: Pair<Float, Float>,
        q11: Pair<Float, Float>
    ): Pair<Float, Float>? {
        var u = 0.5f
        var v = 0.5f
        repeat(8) {
            val bx = q00.first + u * (q10.first - q00.first) +
                v * (q01.first - q00.first) +
                u * v * (q00.first - q10.first - q01.first + q11.first)
            val by = q00.second + u * (q10.second - q00.second) +
                v * (q01.second - q00.second) +
                u * v * (q00.second - q10.second - q01.second + q11.second)
            val fx = bx - point.x
            val fy = by - point.y
            if (fx * fx + fy * fy < 0.25f) return u to v
            val dxu = (q10.first - q00.first) + v * (q00.first - q10.first - q01.first + q11.first)
            val dxv = (q01.first - q00.first) + u * (q00.first - q10.first - q01.first + q11.first)
            val dyu = (q10.second - q00.second) + v * (q00.second - q10.second - q01.second + q11.second)
            val dyv = (q01.second - q00.second) + u * (q00.second - q10.second - q01.second + q11.second)
            val det = dxu * dyv - dxv * dyu
            if (kotlin.math.abs(det) < 1e-5f) return null
            u -= (fx * dyv - fy * dxv) / det
            v -= (fy * dxu - fx * dyu) / det
        }
        val bx = q00.first + u * (q10.first - q00.first) +
            v * (q01.first - q00.first) +
            u * v * (q00.first - q10.first - q01.first + q11.first)
        val by = q00.second + u * (q10.second - q00.second) +
            v * (q01.second - q00.second) +
            u * v * (q00.second - q10.second - q01.second + q11.second)
        if ((bx - point.x) * (bx - point.x) + (by - point.y) * (by - point.y) > 25f) {
            return null
        }
        return u to v
    }

    private fun bilinear(
        p00: Pair<Float, Float>,
        p10: Pair<Float, Float>,
        p01: Pair<Float, Float>,
        p11: Pair<Float, Float>,
        u: Float,
        v: Float
    ): Point = Point(
        p00.first * (1 - u) * (1 - v) + p10.first * u * (1 - v) +
            p01.first * (1 - u) * v + p11.first * u * v,
        p00.second * (1 - u) * (1 - v) + p10.second * u * (1 - v) +
            p01.second * (1 - u) * v + p11.second * u * v
    )

    companion object {
        const val CONTENT_SPACE = 1
        val IDENTITY = StylusCalibration()
    }
}

