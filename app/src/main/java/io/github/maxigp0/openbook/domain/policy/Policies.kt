package io.github.maxigp0.openbook.domain.policy

import io.github.maxigp0.openbook.domain.model.CalibrationRecord
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.Rect
import io.github.maxigp0.openbook.domain.model.ShapeType
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

enum class PalmDecision { PEN, AMBIGUOUS, PALM, GLOVE }

/**
 * Threshold policy for passive capacitive contacts. The app never relies on
 * TOOL_TYPE_STYLUS; the size distribution is the only signal. A calibration
 * record can build a policy, and overlapping distributions are reported rather
 * than hidden.
 */
data class PalmPolicy(
    val acceptThreshold: Float = 0.08f,
    val rejectThreshold: Float = 0.23f,
    val gloveMode: Boolean = false
) {
    init {
        require(acceptThreshold in 0f..1f) { "acceptThreshold must be in [0,1]" }
        require(rejectThreshold in 0f..1f) { "rejectThreshold must be in [0,1]" }
        require(acceptThreshold < rejectThreshold) { "acceptThreshold must be < rejectThreshold" }
    }

    val gap: Float get() = rejectThreshold - acceptThreshold

    val hasMinimumGap: Boolean get() = gap >= MIN_GAP

    fun decide(size: Float): PalmDecision {
        if (gloveMode) return PalmDecision.GLOVE
        return when {
            size <= acceptThreshold -> PalmDecision.PEN
            size >= rejectThreshold -> PalmDecision.PALM
            else -> PalmDecision.AMBIGUOUS
        }
    }

    fun isPalm(size: Float): Boolean = !gloveMode && size >= rejectThreshold

    fun isPenCandidate(size: Float): Boolean = !gloveMode && size <= acceptThreshold

    fun withThresholds(accept: Float, reject: Float): PalmPolicy =
        copy(acceptThreshold = accept, rejectThreshold = reject)

    companion object {
        const val MIN_GAP = 0.15f

        fun fromCalibration(record: CalibrationRecord): PalmPolicy = PalmPolicy(
            acceptThreshold = record.acceptThreshold,
            rejectThreshold = record.rejectThreshold,
            gloveMode = record.gloveMode
        )
    }
}

/**
 * Sentinel promotion policy. A page is promoted only after a deliberate scroll
 * gesture ends: at least 50% visible, dwell >=300 ms, speed <=0.5*minFling,
 * at most one promotion per gesture and a 500 ms debounce.
 */
data class PageAppendPolicy(
    val minVisibleFraction: Float = 0.50f,
    val minDwellMs: Long = 300,
    val debounceMs: Long = 500,
    val velocityFactor: Float = 0.5f
) {
    init {
        require(minVisibleFraction in 0f..1f) { "minVisibleFraction must be in [0,1]" }
        require(minDwellMs >= 0) { "minDwellMs must be non-negative" }
        require(debounceMs >= 0) { "debounceMs must be non-negative" }
        require(velocityFactor > 0f) { "velocityFactor must be positive" }
    }

    fun shouldPromote(
        visibleFraction: Float,
        velocity: Float,
        dwellMs: Long,
        minFlingVelocity: Float,
        alreadyPromotedThisGesture: Boolean = false
    ): Boolean {
        require(minFlingVelocity > 0f) { "minFlingVelocity must be positive" }
        if (alreadyPromotedThisGesture) return false
        return visibleFraction >= minVisibleFraction &&
            abs(velocity) <= velocityFactor * minFlingVelocity &&
            dwellMs >= minDwellMs
    }

    fun canPromoteNow(nowMs: Long, lastPromotionMs: Long): Boolean =
        lastPromotionMs < 0L || nowMs - lastPromotionMs >= debounceMs
}

sealed interface SnapGeometry {
    data class Line(val start: Point, val end: Point) : SnapGeometry
    data class Rectangle(val rect: Rect) : SnapGeometry
    data class Ellipse(val rect: Rect) : SnapGeometry
    data class Triangle(val a: Point, val b: Point, val c: Point) : SnapGeometry
    data class Arrow(val start: Point, val tip: Point, val head: Point) : SnapGeometry
}

sealed interface SnapDecision {
    data object None : SnapDecision
    data object Cancelled : SnapDecision
    data class Snapped(val shape: ShapeType, val geometry: SnapGeometry) : SnapDecision
}

/**
 * Hold-to-snap recognizer. It only runs after the 450 ms dwell and only if the
 * pointer did not move; the tool layer shows the static preview and confirms on
 * lift. Free curves are not forced into a shape.
 */
class ShapeSnapPolicy(
    private val holdMs: Long = 450,
    private val tolerance: Float = 0.14f
) {
    fun evaluate(points: List<Point>, dwellMs: Long, moved: Boolean): SnapDecision {
        if (moved) return SnapDecision.Cancelled
        if (dwellMs < holdMs || points.size < 6) return SnapDecision.None

        val rect = Rect.fromPoints(points)
        val diagonal = hypot(rect.width, rect.height)
        if (diagonal < 16f) return SnapDecision.None
        val closed = points.first().distanceTo(points.last()) <= diagonal * 0.28f

        if (!closed) {
            recognizeLine(points, diagonal)?.let { return SnapDecision.Snapped(ShapeType.LINE, it) }
            recognizeArrow(points, diagonal)?.let { return SnapDecision.Snapped(ShapeType.ARROW, it) }
            return SnapDecision.None
        }

        recognizeRectangle(points, rect)?.let {
            return SnapDecision.Snapped(ShapeType.RECTANGLE, it)
        }
        recognizeTriangle(points)?.let {
            return SnapDecision.Snapped(ShapeType.TRIANGLE, it)
        }
        recognizeEllipse(points, rect)?.let {
            return SnapDecision.Snapped(ShapeType.ELLIPSE, it)
        }
        return SnapDecision.None
    }

    private fun recognizeLine(points: List<Point>, diagonal: Float): SnapGeometry.Line? {
        val start = points.first()
        val end = points.last()
        val length = start.distanceTo(end)
        if (length < diagonal * 0.75f) return null
        val maxDeviation = points.maxOf { distanceToLine(it, start, end) }
        return if (maxDeviation <= tolerance * diagonal) SnapGeometry.Line(start, end) else null
    }

    private fun recognizeArrow(points: List<Point>, diagonal: Float): SnapGeometry.Arrow? {
        if (points.size < 8) return null
        val start = points.first()
        var bestTurn = 0f
        var bestIndex = -1
        val from = (points.size * 0.55f).toInt()
        for (index in from until points.size - 1) {
            val previous = points[index - 1]
            val current = points[index]
            val next = points[index + 1]
            val angle = angleBetween(previous, current, next)
            if (angle > bestTurn) {
                bestTurn = angle
                bestIndex = index
            }
        }
        if (bestIndex < 0 || bestTurn < 55f) return null
        val turn = points[bestIndex]
        val end = points.last()
        val shaft = start.distanceTo(turn)
        val head = turn.distanceTo(end)
        if (shaft < diagonal * 0.55f) return null
        if (head < diagonal * 0.08f || head > shaft * 0.6f) return null
        return SnapGeometry.Arrow(start, turn, end)
    }

    private fun recognizeRectangle(points: List<Point>, rect: Rect): SnapGeometry.Rectangle? {
        val edgeTolerance = maxOf(3f, minOf(rect.width, rect.height) * 0.10f)
        var nearLeft = 0
        var nearRight = 0
        var nearTop = 0
        var nearBottom = 0
        for (point in points) {
            val dl = abs(point.x - rect.left)
            val dr = abs(point.x - rect.right)
            val dt = abs(point.y - rect.top)
            val db = abs(point.y - rect.bottom)
            val nearest = minOf(dl, dr, dt, db)
            if (nearest > edgeTolerance) return null
            if (dl <= edgeTolerance) nearLeft++
            if (dr <= edgeTolerance) nearRight++
            if (dt <= edgeTolerance) nearTop++
            if (db <= edgeTolerance) nearBottom++
        }
        val minimum = maxOf(2, (points.size * 0.08f).toInt())
        if (nearLeft < minimum || nearRight < minimum || nearTop < minimum || nearBottom < minimum) {
            return null
        }
        return SnapGeometry.Rectangle(rect)
    }

    private fun recognizeTriangle(points: List<Point>): SnapGeometry.Triangle? {
        val hull = convexHull(points)
        if (hull.size != 3) return null
        return SnapGeometry.Triangle(hull[0], hull[1], hull[2])
    }

    private fun recognizeEllipse(points: List<Point>, rect: Rect): SnapGeometry.Ellipse? {
        val rx = rect.width / 2f
        val ry = rect.height / 2f
        if (rx <= 0f || ry <= 0f) return null
        val center = rect.center
        val radii = points.map {
            val nx = (it.x - center.x) / rx
            val ny = (it.y - center.y) / ry
            sqrt(nx * nx + ny * ny)
        }
        val mean = radii.average().toFloat()
        if (mean < 0.75f || mean > 1.25f) return null
        val variance = radii.sumOf { (it - mean) * (it - mean).toDouble() } / radii.size
        val deviation = sqrt(variance).toFloat()
        return if (deviation / mean <= 0.18f) SnapGeometry.Ellipse(rect) else null
    }

    private fun distanceToLine(point: Point, start: Point, end: Point): Float {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val length = hypot(dx, dy)
        if (length < 1e-4f) return point.distanceTo(start)
        return abs(dy * point.x - dx * point.y + end.x * start.y - end.y * start.x) / length
    }

    private fun angleBetween(a: Point, b: Point, c: Point): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val bcx = c.x - b.x
        val bcy = c.y - b.y
        val dot = abx * bcx + aby * bcy
        val lengths = hypot(abx, aby) * hypot(bcx, bcy)
        if (lengths < 1e-4f) return 0f
        val cosine = (dot / lengths).coerceIn(-1f, 1f)
        return Math.toDegrees(kotlin.math.acos(cosine).toDouble()).toFloat()
    }

    private fun convexHull(points: List<Point>): List<Point> {
        val sorted = points.distinct().sortedWith(compareBy({ it.x }, { it.y }))
        if (sorted.size < 3) return sorted
        val lower = ArrayList<Point>()
        for (point in sorted) {
            while (lower.size >= 2 && isNonLeftTurn(lower[lower.size - 2], lower.last(), point)) {
                lower.removeAt(lower.size - 1)
            }
            lower.add(point)
        }
        val upper = ArrayList<Point>()
        for (point in sorted.asReversed()) {
            while (upper.size >= 2 && isNonLeftTurn(upper[upper.size - 2], upper.last(), point)) {
                upper.removeAt(upper.size - 1)
            }
            upper.add(point)
        }
        return lower.dropLast(1) + upper.dropLast(1)
    }

    private fun isNonLeftTurn(o: Point, a: Point, b: Point): Boolean {
        val value = cross(o, a, b)
        val scale = maxOf(
            1f,
            abs((a.x - o.x) * (b.y - o.y)) + abs((a.y - o.y) * (b.x - o.x))
        )
        return value <= scale * 1e-5f
    }

    private fun cross(o: Point, a: Point, b: Point): Float =
        (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
}

enum class LayerScope { ACTIVE_LAYER, ALL_VISIBLE }
