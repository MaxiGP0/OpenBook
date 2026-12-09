package io.github.maxigp0.openbook.render.input

import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.StylusCalibration
import kotlin.math.abs
import kotlin.math.sqrt

data class StylusCalibrationFit(
    val calibration: StylusCalibration,
    val maxResidualPx: Float,
    val rmsResidualPx: Float
)

/**
 * Least-squares stylus fit. With 9 samples it solves a quadratic warp; with
 * fewer it falls back to an affine fit and finally to a translation. This keeps
 * the old five-point calibration usable while allowing edge-warp correction.
 */
object StylusCalibrationSolver {
    fun solve(targets: List<Point>, raws: List<Point>): StylusCalibrationFit? {
        if (targets.size != raws.size || targets.size < 3) return null
        val columns = kotlin.math.sqrt(targets.size.toFloat()).toInt()
        val isGrid = columns >= 3 && columns * columns == targets.size
        val calibration = if (isGrid) {
            StylusCalibration(
                gridRaw = raws.flatMap { listOf(it.x, it.y) },
                gridTarget = targets.flatMap { listOf(it.x, it.y) }
            )
        } else {
            val quadratic = raws.size >= 6
            val size = if (quadratic) 6 else 3
            fit(targets, raws, size)
                ?: fit(targets, raws, 3)
                ?: translation(targets, raws)
        }

        val residuals = targets.indices.map { index ->
            val mapped = calibration.map(raws[index])
            val dx = mapped.x - targets[index].x
            val dy = mapped.y - targets[index].y
            sqrt(dx * dx + dy * dy)
        }
        val maxResidual = residuals.maxOrNull() ?: 0f
        val rms = sqrt(residuals.sumOf { (it * it).toDouble() } / residuals.size).toFloat()
        return StylusCalibrationFit(
            calibration = calibration,
            maxResidualPx = maxResidual,
            rmsResidualPx = rms
        )
    }

    private fun fit(targets: List<Point>, raws: List<Point>, size: Int): StylusCalibration? {
        if (raws.size < size) return null
        val normal = Array(size) { DoubleArray(size) }
        val bx = DoubleArray(size)
        val by = DoubleArray(size)
        for (index in targets.indices) {
            val basis = basis(raws[index], size)
            for (row in 0 until size) {
                for (column in 0 until size) {
                    normal[row][column] += basis[row] * basis[column]
                }
                bx[row] += basis[row] * targets[index].x
                by[row] += basis[row] * targets[index].y
            }
        }
        val x = solveLinear(normal, bx) ?: return null
        val y = solveLinear(normal, by) ?: return null
        return if (size == 3) {
            StylusCalibration(
                a = x[0].toFloat(),
                b = x[1].toFloat(),
                c = x[2].toFloat(),
                d = y[0].toFloat(),
                e = y[1].toFloat(),
                f = y[2].toFloat()
            )
        } else {
            val calibration = StylusCalibration(
                a = x[0].toFloat(),
                b = x[1].toFloat(),
                c = x[2].toFloat(),
                g = x[3].toFloat(),
                h = x[4].toFloat(),
                i = x[5].toFloat(),
                d = y[0].toFloat(),
                e = y[1].toFloat(),
                f = y[2].toFloat(),
                j = y[3].toFloat(),
                k = y[4].toFloat(),
                l = y[5].toFloat()
            )
            if (!sane(calibration)) null else calibration
        }
    }

    private fun translation(targets: List<Point>, raws: List<Point>): StylusCalibration {
        val dx = targets.indices.map { targets[it].x - raws[it].x }.average().toFloat()
        val dy = targets.indices.map { targets[it].y - raws[it].y }.average().toFloat()
        return StylusCalibration(1f, 0f, dx, 0f, 1f, dy)
    }

    private fun basis(point: Point, size: Int): DoubleArray = if (size == 3) {
        doubleArrayOf(point.x.toDouble(), point.y.toDouble(), 1.0)
    } else {
        val x = point.x.toDouble()
        val y = point.y.toDouble()
        doubleArrayOf(x, y, 1.0, x * x, x * y, y * y)
    }

    private fun sane(calibration: StylusCalibration): Boolean {
        val affineSane = abs(calibration.a) in 0.5f..2f &&
            abs(calibration.e) in 0.5f..2f &&
            calibration.c.isFinite() && calibration.f.isFinite()
        val quadraticSane = listOf(
            calibration.g, calibration.h, calibration.i,
            calibration.j, calibration.k, calibration.l
        ).all { it.isFinite() && abs(it) < 0.01f }
        return affineSane && quadraticSane
    }

    /** Gaussian elimination with partial pivoting; matrix is copied. */
    private fun solveLinear(matrix: Array<DoubleArray>, vector: DoubleArray): DoubleArray? {
        val size = vector.size
        val a = Array(size) { row -> DoubleArray(size + 1) { col ->
            if (col < size) matrix[row][col] else vector[row]
        } }
        for (pivot in 0 until size) {
            var best = pivot
            for (row in pivot + 1 until size) {
                if (abs(a[row][pivot]) > abs(a[best][pivot])) best = row
            }
            if (abs(a[best][pivot]) < 1e-8) return null
            if (best != pivot) {
                val temp = a[pivot]
                a[pivot] = a[best]
                a[best] = temp
            }
            val divisor = a[pivot][pivot]
            for (col in pivot..size) a[pivot][col] /= divisor
            for (row in 0 until size) {
                if (row == pivot) continue
                val factor = a[row][pivot]
                if (factor == 0.0) continue
                for (col in pivot..size) a[row][col] -= factor * a[pivot][col]
            }
        }
        return DoubleArray(size) { a[it][size] }
    }
}
