package io.github.maxigp0.openbook.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import io.github.maxigp0.openbook.render.BitmapBudget
import io.github.maxigp0.openbook.render.PageRenderer
import io.github.maxigp0.openbook.render.PageRenderData
import kotlin.math.roundToInt

/**
 * Renders one page at export resolution. It deliberately bypasses the screen
 * cache and reserves the transient bitmap pool (A4 at 200 DPI is ~15.5 MB).
 */
class ExportPageRenderer(
    context: Context,
    private val budget: BitmapBudget = BitmapBudget()
) {
    private val renderer = PageRenderer(context, budget)

    fun render(data: PageRenderData, dpi: Int = 200): Bitmap? {
        val width = (data.pageSize.widthPt / 72f * dpi).roundToInt()
        val height = (data.pageSize.heightPt / 72f * dpi).roundToInt()
        if (width <= 0 || height <= 0) return null
        val bitmap = budget.allocateBitmap(width, height, BitmapBudget.Priority.Transient)
            ?: return null
        val scalePercent = (width / 800f * 100f).roundToInt().coerceIn(25, 800)
        renderer.drawFlatInto(Canvas(bitmap), data, width, height, scalePercent)
        return bitmap
    }

    fun release(bitmap: Bitmap) {
        budget.releaseBitmap(bitmap, BitmapBudget.Priority.Transient)
    }

    fun clearPathCache() = renderer.clearPathCache()
}
