package io.github.maxigp0.openbook.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import io.github.maxigp0.openbook.domain.model.LayerId

class PageThumbnailRenderer(
    context: Context,
    private val budget: BitmapBudget
) {
    private val renderer = PageRenderer(context, budget)

    fun render(data: PageRenderData, activeLayerId: LayerId?, widthPx: Int): Bitmap? {
        if (widthPx <= 0) return null
        val scale = (widthPx.toFloat() / PageRibbonLayout.BASE_PAGE_WIDTH * 100f).toInt()
            .coerceIn(10, 100)
        val cache = renderer.buildFlat(data, scale) ?: return null
        return try {
            val width = cache.width
            val height = cache.height
            val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            renderer.drawCache(Canvas(output), cache, android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat()))
            output
        } finally {
            cache.recycle()
        }
    }
}
