package io.github.maxigp0.openbook.pdf

import io.github.maxigp0.openbook.domain.model.PdfCrop

data class PdfPageKey(
    val assetHash: String,
    val pageIndex: Int,
    val scalePercent: Int,
    val crop: String?
) {
    companion object {
        fun of(assetHash: String, pageIndex: Int, scalePercent: Int, crop: PdfCrop?): PdfPageKey {
            val cropKey = crop?.let {
                "${it.left},${it.top},${it.right},${it.bottom},${it.normalizedRotation}"
            }
            return PdfPageKey(assetHash, pageIndex, scalePercent, cropKey)
        }
    }
}
