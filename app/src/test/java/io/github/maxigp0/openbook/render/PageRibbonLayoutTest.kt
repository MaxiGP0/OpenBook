package io.github.maxigp0.openbook.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRibbonLayoutTest {
    private fun layout(pages: Int = 10): PageRibbonLayout = PageRibbonLayout().apply {
        configure(800f, 1280f, pages, 842f / 595f)
    }

    @Test
    fun pageGeometryFitsWidthAndUsesA4Aspect() {
        val ribbon = layout()
        assertEquals(752f, ribbon.displayWidth, 0.01f)
        assertEquals(752f * 842f / 595f, ribbon.displayHeight, 0.01f)
        assertEquals(ribbon.displayHeight + 28f, ribbon.stride, 0.01f)
    }

    @Test
    fun visibleWindowIsActivePlusMinusOne() {
        val ribbon = layout(10)
        val out = IntArray(3)
        assertEquals(2, ribbon.visibleIndices(out))
        assertTrue(out.take(2).toSet() == setOf(0, 1))

        ribbon.scrollToPage(5)
        assertTrue(ribbon.activeIndex() in 4..6)
        assertEquals(3, ribbon.visibleIndices(out))
        assertEquals(4, out[0])
        assertEquals(5, out[1])
        assertEquals(6, out[2])
    }

    @Test
    fun scrollClampsToContentBounds() {
        val ribbon = layout(2)
        ribbon.scrollY = -10_000f
        ribbon.clamp()
        assertEquals(0f, ribbon.scrollY, 0.01f)
        ribbon.scrollY = 10_000f
        ribbon.clamp()
        assertEquals(ribbon.maxScroll(), ribbon.scrollY, 0.01f)
    }

    @Test
    fun panClampsToPageEdges() {
        val ribbon = layout()
        ribbon.panX = 10_000f
        ribbon.clamp()
        assertTrue(ribbon.panX >= 0f)
        ribbon.panX = -10_000f
        ribbon.clamp()
        assertTrue(ribbon.panX <= 0f)
    }

    @Test
    fun noPagesMeansNoVisibleWindow() {
        val ribbon = PageRibbonLayout().apply { configure(800f, 1280f, 0, 1.414f) }
        val out = IntArray(3)
        assertEquals(0, ribbon.visibleIndices(out))
        assertFalse(ribbon.contentHeight > 0f && ribbon.pageCount > 0)
    }
}
