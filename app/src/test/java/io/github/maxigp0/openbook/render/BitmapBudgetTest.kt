package io.github.maxigp0.openbook.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BitmapBudgetTest {
    @Test
    fun contentAndTransientPoolsAreIndependent() {
        val budget = BitmapBudget(contentLimitBytes = 100, transientLimitBytes = 40)
        assertTrue(budget.tryReserve(90, BitmapBudget.Priority.Active))
        assertFalse(budget.tryReserve(20, BitmapBudget.Priority.Active))
        assertTrue(budget.tryReserve(40, BitmapBudget.Priority.Transient))
        assertFalse(budget.tryReserve(1, BitmapBudget.Priority.Transient))
        assertEquals(90L, budget.usedBytes(BitmapBudget.Priority.Active))
        assertEquals(40L, budget.usedBytes(BitmapBudget.Priority.Transient))
    }

    @Test
    fun releaseReturnsCapacityButNeverUnderflows() {
        val budget = BitmapBudget(contentLimitBytes = 100, transientLimitBytes = 40)
        assertTrue(budget.tryReserve(60, BitmapBudget.Priority.Neighbor))
        budget.release(60, BitmapBudget.Priority.Neighbor)
        assertEquals(0L, budget.usedBytes(BitmapBudget.Priority.Neighbor))
        budget.release(30, BitmapBudget.Priority.Neighbor)
        assertEquals(0L, budget.usedBytes(BitmapBudget.Priority.Neighbor))
    }

    @Test
    fun trimAndPeakAreTrackedPerPool() {
        val budget = BitmapBudget(contentLimitBytes = 100, transientLimitBytes = 40)
        assertTrue(budget.tryReserve(70, BitmapBudget.Priority.Draft))
        assertTrue(budget.tryReserve(20, BitmapBudget.Priority.Active))
        assertEquals(90L, budget.peakBytes(BitmapBudget.Priority.Draft))
        budget.trimTo(30, BitmapBudget.Priority.Draft)
        assertEquals(30L, budget.usedBytes(BitmapBudget.Priority.Draft))
        assertEquals(90L, budget.peakBytes(BitmapBudget.Priority.Draft))
    }
}
