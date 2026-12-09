package io.github.maxigp0.openbook.pdf

import kotlin.math.roundToInt

object PdfLimits {
    const val MAX_PAGES = 500
    const val MAX_PAGE_POINTS = 5000f
    const val MAX_RENDER_PIXELS = 3_700_000L
    const val BASE_PAGE_WIDTH_PX = 800f
    const val CACHE_BYTES = 12L * 1024 * 1024
    const val MAX_ASSET_BYTES = 500L * 1024 * 1024
}

data class PdfPageInfo(
    val pageIndex: Int,
    val widthPt: Float,
    val heightPt: Float,
    val rotationDegrees: Int = 0
) {
    val pixelWidthAt1x: Int get() = PdfLimits.BASE_PAGE_WIDTH_PX.roundToInt()

    fun pixelWidth(scalePercent: Int): Int =
        (PdfLimits.BASE_PAGE_WIDTH_PX * scalePercent / 100f).roundToInt()

    fun pixelHeight(scalePercent: Int): Int =
        (PdfLimits.BASE_PAGE_WIDTH_PX * (heightPt / widthPt) * scalePercent / 100f).roundToInt()

    val isSupported: Boolean
        get() {
            if (widthPt <= 0f || heightPt <= 0f) return false
            if (widthPt > PdfLimits.MAX_PAGE_POINTS || heightPt > PdfLimits.MAX_PAGE_POINTS) return false
            val pixels = pixelWidth(200).toLong() * pixelHeight(200).toLong()
            return pixels in 1..PdfLimits.MAX_RENDER_PIXELS
        }
}
