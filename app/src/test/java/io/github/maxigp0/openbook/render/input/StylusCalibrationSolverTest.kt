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
}
