package io.github.maxigp0.openbook.domain.model

data class SentinelPage(
    val template: PaperTemplate,
    val paperColor: Int
)

/**
 * Aggregate of notebook metadata and page order. Layers and elements are not
 * owned here in Phase 2; commands/persistence address them by page/layer IDs.
 * Invariants: pageOrder has no duplicates and matches pages.keys exactly; every
 * page belongs to this notebook.
 */
data class NotebookDocument(
    val notebook: Notebook,
    val pages: Map<PageId, Page>,
    val pageOrder: List<PageId>,
    val sentinel: SentinelPage?
) {
    init {
        require(pageOrder.size == pageOrder.distinct().size) { "pageOrder has duplicates" }
        require(pageOrder.toSet() == pages.keys) { "pageOrder and pages must contain the same IDs" }
        require(pages.values.all { it.notebookId == notebook.id }) {
            "all pages must belong to notebook ${notebook.id.value}"
        }
    }

    fun pageAt(index: Int): Page? = pageOrder.getOrNull(index)?.let { pages[it] }

    fun page(id: PageId): Page? = pages[id]

    fun indexOf(id: PageId): Int = pageOrder.indexOf(id)

    fun withSentinel(sentinel: SentinelPage?): NotebookDocument = copy(sentinel = sentinel)

    fun reorder(newOrder: List<PageId>): NotebookDocument {
        require(newOrder.size == newOrder.distinct().size) { "newOrder has duplicates" }
        require(newOrder.toSet() == pageOrder.toSet()) { "newOrder must keep the same page IDs" }
        return withPositions(newOrder)
    }

    fun insert(page: Page, index: Int): NotebookDocument {
        require(page.notebookId == notebook.id) { "page belongs to another notebook" }
        require(!pages.containsKey(page.id)) { "page already exists" }
        require(index in 0..pageOrder.size) { "index out of bounds" }
        val order = pageOrder.toMutableList().apply { add(index, page.id) }
        val nextPages = pages + (page.id to page)
        return copy(pages = nextPages, pageOrder = order).withPositions(order)
    }

    fun delete(pageId: PageId): NotebookDocument {
        require(pages.containsKey(pageId)) { "page does not exist" }
        val order = pageOrder - pageId
        val nextPages = pages - pageId
        return copy(pages = nextPages, pageOrder = order).withPositions(order)
    }

    /**
     * Duplicates page metadata only. Layers and elements are copied by the
     * command/persistence layer with new IDs; the document aggregate does not
     * own them in Phase 2.
     */
    fun duplicate(pageId: PageId, newPageId: PageId, now: Long): NotebookDocument {
        val source = pages[pageId] ?: error("page does not exist")
        require(newPageId != pageId && !pages.containsKey(newPageId)) { "new page ID is not new" }
        val copy = source.copy(
            id = newPageId,
            position = source.position + 1,
            createdAt = now,
            updatedAt = now
        )
        val index = pageOrder.indexOf(pageId) + 1
        val order = pageOrder.toMutableList().apply { add(index, newPageId) }
        return copy(pages = pages + (newPageId to copy), pageOrder = order).withPositions(order)
    }

    fun anchorFor(pageId: PageId, offsetPx: Float): PageAnchor? =
        if (pages.containsKey(pageId)) PageAnchor(pageId, offsetPx) else null

    fun resolve(anchor: PageAnchor): Int = pageOrder.indexOf(anchor.pageId)

    fun promoteSentinel(newPageId: PageId, now: Long): NotebookDocument {
        val pending = sentinel ?: error("there is no sentinel page")
        require(!pages.containsKey(newPageId)) { "page already exists" }
        val page = Page(
            id = newPageId,
            notebookId = notebook.id,
            position = pageOrder.size,
            template = pending.template,
            paperColor = pending.paperColor,
            background = null,
            createdAt = now,
            updatedAt = now
        )
        val order = pageOrder + newPageId
        return copy(
            pages = pages + (newPageId to page),
            pageOrder = order,
            sentinel = null
        ).withPositions(order)
    }

    private fun withPositions(order: List<PageId>): NotebookDocument {
        val positioned = order.mapIndexed { index, id ->
            val page = pages.getValue(id)
            if (page.position == index) page else page.copy(position = index)
        }
        return copy(
            pages = positioned.associateBy { it.id },
            pageOrder = order
        )
    }
}
