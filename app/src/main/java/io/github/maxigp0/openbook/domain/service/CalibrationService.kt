package io.github.maxigp0.openbook.domain.service

import io.github.maxigp0.openbook.domain.model.CalibrationRecord
import io.github.maxigp0.openbook.domain.model.CalibrationSample
import io.github.maxigp0.openbook.domain.model.ClassProtector
import io.github.maxigp0.openbook.domain.model.ClassStats
import io.github.maxigp0.openbook.domain.model.ContactClass
import io.github.maxigp0.openbook.domain.policy.PalmPolicy
import io.github.maxigp0.openbook.domain.port.CalibrationPort
import io.github.maxigp0.openbook.domain.port.ClockPort
import java.util.UUID

data class CalibrationAnalysis(
    val record: CalibrationRecord,
    val samples: List<CalibrationSample>,
    val overlap: Boolean,
    val gap: Float,
    val message: String
)

/**
 * Pure calibration math: group samples by contact class and protector, compute
 * count/min/median/p95/max, suggest thresholds with a gap and flag overlapping
 * distributions instead of hiding them.
 */
class CalibrationService(
    private val port: CalibrationPort,
    private val clock: ClockPort
) {
    fun analyze(
        samples: List<CalibrationSample>,
        deviceModel: String,
        penDesc: String,
        appBuild: String,
        gloveMode: Boolean = false,
        sessionId: String = UUID.randomUUID().toString()
    ): CalibrationAnalysis {
        require(samples.isNotEmpty()) { "calibration needs at least one sample" }

        val stats = samples
            .groupBy { ClassProtector(it.contactClass, it.protector) }
            .mapValues { (_, group) -> ClassStats.of(group.map { it.size }) }
            .filterValues { it != null }
            .mapValues { it.value!! }

        val penP95 = stats
            .filterKeys { it.contactClass == ContactClass.PEN_TIP }
            .values
            .maxOfOrNull { it.p95 }
            ?: 0.10f
        val palmMin = stats
            .filterKeys { it.contactClass == ContactClass.PALM || it.contactClass == ContactClass.PALM_EDGE }
            .values
            .minOfOrNull { it.min }
            ?: 0.30f

        val accept = (penP95 + 0.02f).coerceIn(0.01f, 0.90f)
        val reject = (palmMin - 0.02f).coerceIn(accept + 0.01f, 0.99f)
        val gap = reject - accept
        val overlap = palmMin <= penP95 || gap < PalmPolicy.MIN_GAP
        val message = if (overlap) {
            "Las distribuciones de punta y palma se solapan (gap ${format(gap)}); usar guante o umbral manual."
        } else {
            "Separación suficiente (gap ${format(gap)})."
        }

        val record = CalibrationRecord(
            id = 0L,
            sessionId = sessionId,
            createdAt = clock.now(),
            deviceModel = deviceModel,
            penDesc = penDesc,
            sampleCount = samples.size,
            classStats = stats,
            acceptThreshold = accept,
            rejectThreshold = reject,
            gap = gap,
            gloveMode = gloveMode,
            appBuild = appBuild
        )
        return CalibrationAnalysis(
            record = record,
            samples = samples,
            overlap = overlap,
            gap = gap,
            message = message
        )
    }

    suspend fun save(analysis: CalibrationAnalysis): Result<CalibrationRecord> = try {
        port.save(analysis.record, analysis.samples)
        Result.success(analysis.record)
    } catch (t: Throwable) {
        Result.failure(t)
    }

    suspend fun active(): CalibrationRecord? = port.active()

    suspend fun reset(): Result<Unit> = try {
        port.clear()
        Result.success(Unit)
    } catch (t: Throwable) {
        Result.failure(t)
    }

    fun shouldResetForDevice(record: CalibrationRecord, currentDeviceModel: String): Boolean =
        record.deviceModel != currentDeviceModel

    private fun format(value: Float): String = String.format(java.util.Locale.US, "%.3f", value)
}
