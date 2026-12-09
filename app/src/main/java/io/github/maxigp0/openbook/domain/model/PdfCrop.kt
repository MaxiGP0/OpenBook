package io.github.maxigp0.openbook.domain.model

/**
 * Crop of a PDF page in page points, with the source page rotation normalized
 * to 0/90/180/270. The source page index lives in [PageBackground] or
 * [PdfCropElement], not here.
 */
data class PdfCrop(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val rotation: Int = 0
) {
    init {
        require(left < right) { "left must be < right" }
        require(top < bottom) { "top must be < bottom" }
        require(rotation % 90 == 0) { "rotation must be a multiple of 90" }
    }

    val width: Float get() = right - left
    val height: Float get() = bottom - top

    val normalizedRotation: Int get() = ((rotation % 360) + 360) % 360

    fun normalized(): PdfCrop = copy(rotation = normalizedRotation)

    fun rotatedWidth(): Float = if (normalizedRotation == 90 || normalizedRotation == 270) height else width

    fun rotatedHeight(): Float = if (normalizedRotation == 90 || normalizedRotation == 270) width else height
}
