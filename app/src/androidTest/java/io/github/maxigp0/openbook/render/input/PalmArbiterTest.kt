package io.github.maxigp0.openbook.render.input

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.domain.model.Tool
import io.github.maxigp0.openbook.domain.policy.PalmPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PalmArbiterTest {
    private val policy = PalmPolicy(acceptThreshold = 0.08f, rejectThreshold = 0.23f)

    private fun pointer(
        id: Int,
        size: Float,
        order: Int = id,
        pressure: Float = 0.5f,
        moved: Boolean = false
    ) = PointerInput(
        pointerId = id,
        order = order,
        size = size,
        major = size,
        minor = size,
        pressure = pressure,
        toolType = 1,
        moved = moved
    )

    private fun arbiter(
        surface: Surface = Surface.CANVAS,
        filter: Boolean = true,
        glove: Boolean = false
    ) = PalmArbiter(
        if (glove) policy.copy(gloveMode = true) else policy,
        surface,
        filter
    )

    @Test
    fun penDrawsAndPalmIsDiscardedOnCanvas() {
        val pen = arbiter()
        assertEquals(
            RoutingDecision.CANVAS,
            pen.decide(PalmAction.DOWN, listOf(pointer(1, 0.05f)))
        )
        val palm = arbiter()
        assertEquals(
            RoutingDecision.DISCARD,
            palm.decide(PalmAction.DOWN, listOf(pointer(1, 0.32f)))
        )
    }

    @Test
    fun palmFirstDoesNotBlockLaterPen() {
        val arbiter = arbiter()
        assertEquals(
            RoutingDecision.DISCARD,
            arbiter.decide(PalmAction.DOWN, listOf(pointer(1, 0.32f)))
        )
        assertEquals(
            RoutingDecision.CANVAS,
            arbiter.decide(
                PalmAction.POINTER_DOWN,
                listOf(pointer(1, 0.32f), pointer(2, 0.05f))
            )
        )
        assertEquals(PalmState.Drawing, arbiter.state())
    }

    @Test
    fun palmDuringActiveStrokeIsInert() {
        val arbiter = arbiter()
        assertEquals(
            RoutingDecision.CANVAS,
            arbiter.decide(PalmAction.DOWN, listOf(pointer(1, 0.05f)))
        )
        assertEquals(
            RoutingDecision.CANVAS,
            arbiter.decide(
                PalmAction.POINTER_DOWN,
                listOf(pointer(1, 0.05f), pointer(2, 0.34f))
            )
        )
        assertEquals(
            RoutingDecision.CANVAS,
            arbiter.decide(
                PalmAction.MOVE,
                listOf(pointer(1, 0.05f, moved = true), pointer(2, 0.34f, moved = true))
            )
        )
    }

    @Test
    fun twoSimilarContactsNavigate() {
        val arbiter = arbiter()
        assertEquals(
            RoutingDecision.NAVIGATE,
            arbiter.decide(
                PalmAction.POINTER_DOWN,
                listOf(
                    pointer(1, 0.12f, moved = true),
                    pointer(2, 0.13f, moved = true)
                )
            )
        )
        assertEquals(PalmState.Navigating, arbiter.state())
    }

    @Test
    fun chromeRejectsPalmAndAllowsSmallTap() {
        val chrome = arbiter(surface = Surface.CHROME)
        assertEquals(RoutingDecision.DISCARD, chrome.decide(PalmAction.DOWN, listOf(pointer(1, 0.40f))))
        assertEquals(RoutingDecision.UI, chrome.decide(PalmAction.DOWN, listOf(pointer(2, 0.03f))))
    }

    @Test
    fun gloveModeAndFilterOffBypassPalmRejection() {
        val glove = arbiter(surface = Surface.CHROME, glove = true)
        assertEquals(RoutingDecision.UI, glove.decide(PalmAction.DOWN, listOf(pointer(1, 0.50f))))

        val off = arbiter(filter = false)
        assertEquals(RoutingDecision.CANVAS, off.decide(PalmAction.DOWN, listOf(pointer(1, 0.50f))))
    }

    @Test
    fun filterOffStillRoutesTwoContactsToNavigation() {
        val off = arbiter(filter = false)
        assertEquals(
            RoutingDecision.NAVIGATE,
            off.decide(
                PalmAction.POINTER_DOWN,
                listOf(pointer(1, 0.30f), pointer(2, 0.31f))
            )
        )
    }

    @Test
    fun handToolNavigatesWithoutDrawing() {
        val arbiter = arbiter()
        assertEquals(
            RoutingDecision.NAVIGATE,
            arbiter.decide(PalmAction.DOWN, listOf(pointer(1, 0.05f)), Tool.HAND)
        )
        assertEquals(PalmState.Navigating, arbiter.state())
    }

    @Test
    fun rootGateClassifiesSurfaces() {
        val gate = RootInputGate()
        assertEquals(RoutingDecision.UI, gate.classify(Surface.CHROME, 0.03f))
        assertEquals(RoutingDecision.DISCARD, gate.classify(Surface.CHROME, 0.30f))
        assertEquals(RoutingDecision.CANVAS, gate.classify(Surface.CANVAS, 0.03f))
        assertEquals(RoutingDecision.DISCARD, gate.classify(Surface.CANVAS, 0.30f))
        gate.palmFilterEnabled = false
        assertEquals(RoutingDecision.UI, gate.classify(Surface.CHROME, 0.30f))
        assertTrue(gate.lastDecision() == null)
    }

    @Test
    fun contactSampleCsvCarriesNoInkCoordinates() {
        val arbiter = arbiter()
        arbiter.decide(PalmAction.DOWN, listOf(pointer(1, 0.05f)))
        val sample = arbiter.sample() ?: error("sample")
        val csv = sample.toCsv()
        assertTrue(csv.startsWith("INPUT,"))
        assertTrue(csv.contains(",CANVAS,"))
        assertTrue(csv.contains(",PEN_TIP,"))
    }
}
