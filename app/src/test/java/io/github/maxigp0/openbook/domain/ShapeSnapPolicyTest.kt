package io.github.maxigp0.openbook.domain

import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.ShapeType
import io.github.maxigp0.openbook.domain.policy.ShapeSnapPolicy
import io.github.maxigp0.openbook.domain.policy.SnapDecision
import io.github.maxigp0.openbook.domain.policy.SnapGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class ShapeSnapPolicyTest {
    private val policy = ShapeSnapPolicy()

    @Test
    fun recognizesLine() {
        val points = (0..10).map { Point(it * 10f, it * 3f) }
        val decision = policy.evaluate(points, dwellMs = 450, moved = false)

        val snapped = decision as SnapDecision.Snapped
        assertEquals(ShapeType.LINE, snapped.shape)
        assertTrue(snapped.geometry is SnapGeometry.Line)
    }

    @Test
    fun recognizesRectangle() {
        val points = buildList {
            for (i in 0..10) add(Point(i * 10f, 0f))
            for (i in 1..10) add(Point(100f, i * 10f))
            for (i in 1..10) add(Point(100f - i * 10f, 100f))
            for (i in 1..10) add(Point(0f, 100f - i * 10f))
        }
        val decision = policy.evaluate(points, dwellMs = 450, moved = false)

        val snapped = decision as SnapDecision.Snapped
        assertEquals(ShapeType.RECTANGLE, snapped.shape)
        assertTrue(snapped.geometry is SnapGeometry.Rectangle)
    }

    @Test
    fun recognizesEllipse() {
        val points = buildList {
            for (i in 0 until 36) {
                val angle = (i * 10.0) * PI / 180.0
                add(Point((50f + 50f * cos(angle)).toFloat(), (50f + 30f * sin(angle)).toFloat()))
            }
            add(Point(100f, 50f))
        }
        val decision = policy.evaluate(points, dwellMs = 450, moved = false)

        val snapped = decision as SnapDecision.Snapped
        assertEquals(ShapeType.ELLIPSE, snapped.shape)
        assertTrue(snapped.geometry is SnapGeometry.Ellipse)
    }

    @Test
    fun recognizesTriangle() {
        val a = Point(0f, 0f)
        val b = Point(100f, 0f)
        val c = Point(50f, 80f)
        fun lerp(from: Point, to: Point, t: Float) =
            Point(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t)
        val points = buildList {
            for (i in 0..10) add(lerp(a, b, i / 10f))
            for (i in 1..10) add(lerp(b, c, i / 10f))
            for (i in 1..10) add(lerp(c, a, i / 10f))
        }
        val decision = policy.evaluate(points, dwellMs = 450, moved = false)

        val snapped = decision as SnapDecision.Snapped
        assertEquals(ShapeType.TRIANGLE, snapped.shape)
        assertTrue(snapped.geometry is SnapGeometry.Triangle)
    }

    @Test
    fun recognizesArrow() {
        val points = buildList {
            for (i in 0..10) add(Point(i * 8f, 50f))
            add(Point(80f, 20f))
        }
        val decision = policy.evaluate(points, dwellMs = 450, moved = false)

        val snapped = decision as SnapDecision.Snapped
        assertEquals(ShapeType.ARROW, snapped.shape)
        assertTrue(snapped.geometry is SnapGeometry.Arrow)
    }

    @Test
    fun movedGestureIsCancelledBeforeMatching() {
        val points = (0..10).map { Point(it * 10f, 0f) }
        assertEquals(SnapDecision.Cancelled, policy.evaluate(points, dwellMs = 450, moved = true))
    }

    @Test
    fun shortDwellDoesNotSnap() {
        val points = (0..10).map { Point(it * 10f, 0f) }
        assertEquals(SnapDecision.None, policy.evaluate(points, dwellMs = 449, moved = false))
    }

    @Test
    fun freeCurveDoesNotSnap() {
        val points = (0..20).map { index ->
            Point(index * 5f, 50f + 30f * sin(index * 0.9).toFloat())
        }
        val decision = policy.evaluate(points, dwellMs = 450, moved = false)
        assertEquals(SnapDecision.None, decision)
    }
}
