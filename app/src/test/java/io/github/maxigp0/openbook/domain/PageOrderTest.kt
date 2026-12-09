package io.github.maxigp0.openbook.domain

import io.github.maxigp0.openbook.domain.model.NotebookDocument
import io.github.maxigp0.openbook.domain.model.PageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PageOrderTest {
    @Test
    fun reorderKeepsStableIdsAndUpdatesPositions() {
        val document = testDocument()
        val reordered = document.reorder(
            listOf(PageId("p3"), PageId("p1"), PageId("p2"))
        )

        assertEquals(listOf("p3", "p1", "p2"), reordered.pageOrder.map { it.value })
        assertEquals("p3", reordered.pageAt(0)?.id?.value)
        assertEquals(0, reordered.pageAt(0)?.position)
        assertEquals(1, reordered.pageAt(1)?.position)
        assertEquals(2, reordered.pageAt(2)?.position)
        assertEquals(document.pages.keys, reordered.pages.keys)
    }

    @Test
    fun insertDeleteAndDuplicateKeepOrderConsistent() {
        val document = testDocument()
        val inserted = document.insert(testPage("p4", position = 99), 1)
        assertEquals(listOf("p1", "p4", "p2", "p3"), inserted.pageOrder.map { it.value })
        assertEquals(1, inserted.pageAt(1)?.position)

        val deleted = inserted.delete(PageId("p1"))
        assertEquals(listOf("p4", "p2", "p3"), deleted.pageOrder.map { it.value })
        assertEquals(0, deleted.pageAt(0)?.position)

        val duplicated = deleted.duplicate(PageId("p2"), PageId("p5"), now = 2_000L)
        assertEquals(listOf("p4", "p2", "p5", "p3"), duplicated.pageOrder.map { it.value })
        assertEquals("p5", duplicated.pageAt(2)?.id?.value)
        assertEquals(2_000L, duplicated.pageAt(2)?.createdAt)
        assertEquals("p2", deleted.pageAt(1)?.id?.value)
    }

    @Test
    fun anchorSurvivesReorderByPageId() {
        val document = testDocument()
        val anchor = document.anchorFor(PageId("p2"), offsetPx = 42f)
        requireNotNull(anchor)

        val reordered = document.reorder(
            listOf(PageId("p3"), PageId("p2"), PageId("p1"))
        )
        assertEquals("p2", anchor.pageId.value)
        assertEquals(42f, anchor.offsetPx, 0.001f)
        assertEquals(1, reordered.resolve(anchor))
    }

    @Test
    fun sentinelPromotionMaterializesThePageAndClearsSentinel() {
        val document = testDocument()
        val promoted = document.promoteSentinel(PageId("p9"), now = 3_000L)

        assertNull(promoted.sentinel)
        assertEquals(listOf("p1", "p2", "p3", "p9"), promoted.pageOrder.map { it.value })
        assertEquals(3, promoted.pageAt(3)?.position)
        assertEquals(promoted.notebook.defaultTemplate, promoted.pageAt(3)?.template)
        assertEquals(3_000L, promoted.pageAt(3)?.createdAt)
    }

    @Test
    fun invariantRejectsMissingOrDuplicatePages() {
        val page = testPage("p1")
        assertThrows(IllegalArgumentException::class.java) {
            NotebookDocument(
                notebook = testNotebook(),
                pages = mapOf(page.id to page),
                pageOrder = listOf(page.id, page.id),
                sentinel = null
            )
        }
    }
}
