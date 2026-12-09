package io.github.maxigp0.openbook.render

import android.graphics.Path
import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.model.Transform

/**
 * Reuses one [Path] per immutable stroke and render scale. Paths are page-space
 * geometry, so zoom/render-scale changes produce separate entries. The cache is
 * bounded and cleared when the document or element identity changes.
 */
class StrokePathCache(private val maxEntries: Int = 12_000) {
    private data class Key(
        val id: ElementId,
        val updatedAt: Long,
        val transform: Transform,
        val width: Int,
        val height: Int,
        val pageWidthPt: Float,
        val pageHeightPt: Float
    )

    private val entries = object : LinkedHashMap<Key, Path>(256, 0.75f, true) {}

    fun get(
        stroke: StrokeElement,
        pageSize: PageSize,
        width: Int,
        height: Int,
        build: (Path) -> Unit
    ): Path {
        val key = Key(
            stroke.id,
            stroke.updatedAt,
            stroke.transform,
            width,
            height,
            pageSize.widthPt,
            pageSize.heightPt
        )
        entries[key]?.let { return it }
        val path = Path()
        build(path)
        if (entries.size >= maxEntries) entries.clear()
        entries[key] = path
        return path
    }

    fun size(): Int = entries.size

    fun clear() = entries.clear()
}
