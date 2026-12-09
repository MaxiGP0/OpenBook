package io.github.maxigp0.openbook.render

import io.github.maxigp0.openbook.domain.model.Rect

data class DirtyRegion(val rect: Rect) {
    val isEmpty: Boolean get() = rect.isDegenerate

    fun union(other: DirtyRegion): DirtyRegion =
        DirtyRegion(rect.union(other.rect))

    fun padded(margin: Float): DirtyRegion =
        DirtyRegion(rect.expanded(margin))

    companion object {
        val EMPTY = DirtyRegion(Rect.EMPTY)
    }
}
