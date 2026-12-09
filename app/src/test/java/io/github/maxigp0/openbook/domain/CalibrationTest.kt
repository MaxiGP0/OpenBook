package io.github.maxigp0.openbook.domain

import io.github.maxigp0.openbook.domain.model.CalibrationSample
import io.github.maxigp0.openbook.domain.model.ClassProtector
import io.github.maxigp0.openbook.domain.model.ContactClass
import io.github.maxigp0.openbook.domain.policy.PalmDecision
import io.github.maxigp0.openbook.domain.policy.PalmPolicy
import io.github.maxigp0.openbook.domain.service.CalibrationService
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationTest {
    private fun sample(
        size: Float,
        contactClass: ContactClass,
        protector: Boolean = false,
        timestamp: Long = 1_000L
    ): CalibrationSample = CalibrationSample(
        id = 0L,
        sessionId = "session",
        contactClass = contactClass,
        size = size,
        major = null,
        minor = null,
        protector = protector,
        timestamp = timestamp
    )

    @Test
    fun computesStatsPerClassAndProtector() {
        val samples = listOf(
            sample(0.03f, ContactClass.PEN_TIP),
            sample(0.04f, ContactClass.PEN_TIP),
            sample(0.05f, ContactClass.PEN_TIP),
            sample(0.06f, ContactClass.PEN_TIP),
            sample(0.30f, ContactClass.PALM),
            sample(0.35f, ContactClass.PALM),
            sample(0.40f, ContactClass.PALM),
            sample(0.05f, ContactClass.PEN_TIP, protector = true)
        )
        val service = CalibrationService(FakeCalibrationPort(), FixedClock(2_000L))
        val analysis = service.analyze(samples, "IT-801B", "passive", "test")

        val pen = analysis.record.classStats.getValue(ClassProtector(ContactClass.PEN_TIP, false))
        assertEquals(4, pen.count)
        assertEquals(0.045f, pen.median, 0.0001f)
        assertEquals(0.06f, pen.p95, 0.0001f)
        assertEquals(0.03f, pen.min, 0.0001f)
        assertEquals(0.06f, pen.max, 0.0001f)

        val palm = analysis.record.classStats.getValue(ClassProtector(ContactClass.PALM, false))
        assertEquals(3, palm.count)
        assertEquals(0.30f, palm.min, 0.0001f)
        assertEquals(0.35f, palm.median, 0.0001f)
        assertEquals(0.40f, palm.p95, 0.0001f)

        assertEquals(8, analysis.record.sampleCount)
        assertEquals(0.08f, analysis.record.acceptThreshold, 0.0001f)
        assertEquals(0.28f, analysis.record.rejectThreshold, 0.0001f)
        assertEquals(0.20f, analysis.gap, 0.0001f)
        assertFalse(analysis.overlap)
    }

    @Test
    fun detectsOverlappingDistributions() {
        val samples = listOf(
            sample(0.18f, ContactClass.PEN_TIP),
            sample(0.19f, ContactClass.PEN_TIP),
            sample(0.20f, ContactClass.PEN_TIP),
            sample(0.21f, ContactClass.PALM),
            sample(0.22f, ContactClass.PALM)
        )
        val service = CalibrationService(FakeCalibrationPort(), FixedClock(2_000L))
        val analysis = service.analyze(samples, "IT-801B", "passive", "test")

        assertTrue(analysis.overlap)
        assertTrue(analysis.gap < PalmPolicy.MIN_GAP)
        assertTrue(analysis.message.contains("solapan"))
    }

    @Test
    fun savesLoadsAndResetsThroughPort() = runTest {
        val port = FakeCalibrationPort()
        val service = CalibrationService(port, FixedClock(2_000L))
        val analysis = service.analyze(
            listOf(sample(0.04f, ContactClass.PEN_TIP), sample(0.32f, ContactClass.PALM)),
            "IT-801B",
            "passive",
            "test"
        )

        assertTrue(service.save(analysis).isSuccess)
        assertEquals(1, port.saveCount)
        assertEquals(analysis.record, service.active())

        assertTrue(service.reset().isSuccess)
        assertNull(service.active())
    }

    @Test
    fun deviceChangeRequiresReset() {
        val port = FakeCalibrationPort()
        val service = CalibrationService(port, FixedClock(2_000L))
        val analysis = service.analyze(
            listOf(sample(0.04f, ContactClass.PEN_TIP), sample(0.32f, ContactClass.PALM)),
            "IT-801B",
            "passive",
            "test"
        )

        assertFalse(service.shouldResetForDevice(analysis.record, "IT-801B"))
        assertTrue(service.shouldResetForDevice(analysis.record, "OTHER"))
    }

    @Test
    fun palmPolicyClassifiesAndReportsGap() {
        val policy = PalmPolicy()
        assertEquals(PalmDecision.PEN, policy.decide(0.05f))
        assertEquals(PalmDecision.AMBIGUOUS, policy.decide(0.15f))
        assertEquals(PalmDecision.PALM, policy.decide(0.30f))
        assertTrue(policy.hasMinimumGap)
        assertEquals(PalmDecision.GLOVE, policy.copy(gloveMode = true).decide(0.90f))
    }
}
