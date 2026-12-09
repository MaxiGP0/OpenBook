package io.github.maxigp0.openbook.render.input

import io.github.maxigp0.openbook.domain.model.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StylusCalibrationSolverTest {
    private val targets = listOf(
        Point(80f, 120f),
        Point(720f, 120f),
        Point(400f, 600f),
        Point(80f, 1000f),
        Point(720f, 1000f)
    )

    @Test
    fun constantOffsetIsCorrected() {
        val raws = targets.map { Point(it.x + 36f, it.y - 24f) }
        val fit = StylusCalibrationSolver.solve(targets, raws)
        assertNotNull(fit)
        fit!!
        assertEquals(1f, fit.calibration.a, 0.01f)
        assertEquals(1f, fit.calibration.e, 0.01f)
        assertEquals(-36f, fit.calibration.c, 0.5f)
        assertEquals(24f, fit.calibration.f, 0.5f)
        assertTrue(fit.maxResidualPx < 1f)
    }

    @Test
    fun scaleAndOffsetAreCorrected() {
        val raws = targets.map { Point(it.x * 0.96f + 12f, it.y * 0.94f + 20f) }
        val fit = StylusCalibrationSolver.solve(targets, raws)
        assertNotNull(fit)
        fit!!
        targets.forEachIndexed { index, target ->
            val mapped = fit.calibration.map(raws[index])
            assertEquals(target.x, mapped.x, 2f)
            assertEquals(target.y, mapped.y, 2f)
        }
    }

    @Test
    fun sixteenPointsUseLocalGridInterpolation() {
        val grid = ArrayList<Point>(16)
        val columns = 4
        for (row in 0 until columns) {
            for (column in 0 until columns) {
                grid.add(Point(80f + column * 210f, 120f + row * 280f))
            }
        }
        val raws = grid.map { point ->
            Point(point.x + 18f + point.y * 0.01f, point.y - 12f - point.x * 0.008f)
        }
        val fit = StylusCalibrationSolver.solve(grid, raws)
        assertNotNull(fit)
        fit!!
        assertEquals(32, fit.calibration.gridRaw.size)
        grid.forEachIndexed { index, target ->
            val mapped = fit.calibration.map(raws[index])
            assertEquals(target.x, mapped.x, 1f)
            assertEquals(target.y, mapped.y, 1f)
        }
    }

    @Test
    fun ninePointsCorrectQuadraticEdgeWarp() {
        val grid = ArrayList<Point>(9)
        for (row in 0 until 3) {
            for (column in 0 until 3) {
                grid.add(Point(100f + column * 300f, 150f + row * 400f))
            }
        }
        val raws = grid.map { point ->
            val dx = (point.x - 400f) / 400f
            val dy = (point.y - 550f) / 450f
            Point(
                point.x + 28f * dx * dx + 10f * dy,
                point.y + 22f * dy * dy - 8f * dx
            )
        }
        val fit = StylusCalibrationSolver.solve(grid, raws)
        assertNotNull(fit)
        fit!!
        grid.forEachIndexed { index, target ->
            val mapped = fit.calibration.map(raws[index])
            assertEquals(target.x, mapped.x, 2f)
            assertEquals(target.y, mapped.y, 2f)
        }
        assertTrue(fit.maxResidualPx < 2f)
    }
}
