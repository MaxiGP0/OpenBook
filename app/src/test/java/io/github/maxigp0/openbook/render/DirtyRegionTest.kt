package io.github.maxigp0.openbook.render

import io.github.maxigp0.openbook.domain.model.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DirtyRegionTest {
    @Test
    fun unionCoversBothRectangles() {
        val a = DirtyRegion(Rect(10f, 10f, 20f, 20f))
        val b = DirtyRegion(Rect(15f, 5f, 30f, 18f))
        val union = a.union(b)
        assertEquals(Rect(10f, 5f, 30f, 20f), union.rect)
    }

    @Test
    fun paddingExpandsAndEmptyStaysEmpty() {
        val region = DirtyRegion(Rect(10f, 10f, 20f, 20f)).padded(2f)
        assertEquals(Rect(8f, 8f, 22f, 22f), region.rect)
        assertTrue(DirtyRegion.EMPTY.isEmpty)
    }
}
