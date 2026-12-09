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
 * Least-squares affine fit from raw touch points to displayed targets. It
 * falls back to a translation when the points are collinear or the matrix is
 * ill-conditioned.
 */
object StylusCalibrationSolver {
    fun solve(targets: List<Point>, raws: List<Point>): StylusCalibrationFit? {
        if (targets.size != raws.size || targets.size < 3) return null
        val n = targets.size
        val sumX = raws.sumOf { it.x.toDouble() }
        val sumY = raws.sumOf { it.y.toDouble() }
        val sumXX = raws.sumOf { it.x.toDouble() * it.x }
        val sumYY = raws.sumOf { it.y.toDouble() * it.y }
        val sumXY = raws.sumOf { it.x.toDouble() * it.y }
        val normal = doubleArrayOf(
            sumXX, sumXY, sumX,
            sumXY, sumYY, sumY,
            sumX, sumY, n.toDouble()
        )
        val tx = targets.sumOf { it.x.toDouble() }
        val ty = targets.sumOf { it.y.toDouble() }
        val bx = doubleArrayOf(0.0, 0.0, tx)
        val by = doubleArrayOf(0.0, 0.0, ty)
        for (index in 0 until n) {
            val raw = raws[index]
            val target = targets[index]
            bx[0] += raw.x * target.x
            bx[1] += raw.y * target.x
            by[0] += raw.x * target.y
            by[1] += raw.y * target.y
        }

        val xCoefficients = solve3(normal, bx)
        val yCoefficients = solve3(normal, by)
        val calibration = if (xCoefficients != null && yCoefficients != null) {
            StylusCalibration(
                a = xCoefficients[0].toFloat(),
                b = xCoefficients[1].toFloat(),
                c = xCoefficients[2].toFloat(),
                d = yCoefficients[0].toFloat(),
                e = yCoefficients[1].toFloat(),
                f = yCoefficients[2].toFloat()
            )
        } else {
            val dx = targets.indices.map { targets[it].x - raws[it].x }.average().toFloat()
            val dy = targets.indices.map { targets[it].y - raws[it].y }.average().toFloat()
            StylusCalibration(1f, 0f, dx, 0f, 1f, dy)
        }

        val residuals = targets.indices.map { index ->
            val mapped = calibration.map(raws[index])
            val dx = mapped.x - targets[index].x
            val dy = mapped.y - targets[index].y
            sqrt(dx * dx + dy * dy)
        }
        val maxResidual = residuals.maxOrNull() ?: 0f
        val rms = sqrt(residuals.sumOf { (it * it).toDouble() } / residuals.size).toFloat()
        val sane = abs(calibration.a) in 0.5f..2f &&
            abs(calibration.e) in 0.5f..2f &&
            calibration.c.isFinite() && calibration.f.isFinite()
        return StylusCalibrationFit(
            calibration = if (sane) calibration else {
                val dx = targets.indices.map { targets[it].x - raws[it].x }.average().toFloat()
                val dy = targets.indices.map { targets[it].y - raws[it].y }.average().toFloat()
                StylusCalibration(1f, 0f, dx, 0f, 1f, dy)
            },
            maxResidualPx = maxResidual,
            rmsResidualPx = rms
        )
    }

    private fun solve3(matrix: DoubleArray, vector: DoubleArray): DoubleArray? {
        val a = Array(3) { row -> Array(4) { col -> if (col < 3) matrix[row * 3 + col] else vector[row] } }
        for (pivot in 0 until 3) {
            var best = pivot
            for (row in pivot + 1 until 3) {
                if (abs(a[row][pivot]) > abs(a[best][pivot])) best = row
            }
            if (abs(a[best][pivot]) < 1e-6) return null
            if (best != pivot) {
                val temp = a[pivot]
                a[pivot] = a[best]
                a[best] = temp
            }
            val divisor = a[pivot][pivot]
            for (col in pivot..3) a[pivot][col] /= divisor
            for (row in 0 until 3) {
                if (row == pivot) continue
                val factor = a[row][pivot]
                if (factor == 0.0) continue
                for (col in pivot..3) a[row][col] -= factor * a[pivot][col]
            }
        }
        return doubleArrayOf(a[0][3], a[1][3], a[2][3])
    }
}
