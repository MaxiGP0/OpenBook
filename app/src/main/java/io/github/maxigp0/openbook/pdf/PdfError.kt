package io.github.maxigp0.openbook.pdf

sealed class PdfError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    data object NotFound : PdfError("PDF file not found")
    data object PasswordRequired : PdfError("PDF requires a password")
    data class TooManyPages(val count: Int) : PdfError("PDF has $count pages; maximum is 500")
    data class PageTooLarge(
        val pageIndex: Int,
        val widthPt: Float,
        val heightPt: Float
    ) : PdfError("Page $pageIndex is too large: ${widthPt}x${heightPt} pt")

    data class RenderTooLarge(
        val pageIndex: Int,
        val widthPx: Int,
        val heightPx: Int
    ) : PdfError("Page $pageIndex render is too large: ${widthPx}x${heightPx} px")

    data class Corrupt(val reason: Throwable? = null) : PdfError("PDF is corrupt or unsupported", reason)
    data class RenderFailed(val reason: Throwable? = null) : PdfError("PDF page render failed", reason)
    data object Cancelled : PdfError("PDF render cancelled")
}
