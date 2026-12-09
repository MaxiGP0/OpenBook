package io.github.maxigp0.openbook.domain.model

/**
 * Transient selection state. It never belongs to the document and is not
 * persisted; the canvas overlays lasso/bounds/handles from this value.
 */
data class Selection(
    val ids: Set<ElementId> = emptySet(),
    val bounds: Rect? = null,
    val transformInProgress: Transform? = null,
    val activeLayerOnly: Boolean = true
) {
    val isEmpty: Boolean get() = ids.isEmpty()

    fun toggle(id: ElementId): Selection {
        val nextIds = if (ids.contains(id)) ids - id else ids + id
        return copy(ids = nextIds, transformInProgress = null)
    }

    fun withIds(ids: Set<ElementId>, bounds: Rect?): Selection =
        copy(ids = ids, bounds = bounds, transformInProgress = null)

    fun beginTransform(transform: Transform): Selection =
        copy(transformInProgress = transform)

    fun commitTransform(): Selection = copy(transformInProgress = null)

    fun cancelTransform(): Selection = copy(transformInProgress = null)

    fun transformedBounds(): Rect? =
        bounds?.let { transformInProgress?.map(it) ?: it }

    fun clear(): Selection = Selection(activeLayerOnly = activeLayerOnly)
}
