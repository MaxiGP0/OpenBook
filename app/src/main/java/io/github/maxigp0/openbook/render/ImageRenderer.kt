package io.github.maxigp0.openbook.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import io.github.maxigp0.openbook.domain.model.ImageElement
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.PdfCropElement

class ImageRenderer {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val dest = RectF()

    fun draw(
        canvas: Canvas,
        element: ImageElement,
        data: PageRenderData,
        width: Int,
        height: Int,
        alpha: Int
    ) {
        drawBitmap(
            canvas,
            element.assetHash,
            element.frame,
            element.transform,
            element.style.alpha,
            data,
            width,
            height,
            alpha
        )
    }

    fun draw(
        canvas: Canvas,
        element: PdfCropElement,
        data: PageRenderData,
        width: Int,
        height: Int,
        alpha: Int
    ) {
        drawBitmap(
            canvas,
            element.assetHash,
            element.frame,
            element.transform,
            element.style.alpha,
            data,
            width,
            height,
            alpha
        )
    }

    private fun drawBitmap(
        canvas: Canvas,
        hash: io.github.maxigp0.openbook.domain.model.AssetHash,
        frame: io.github.maxigp0.openbook.domain.model.Rect,
        transform: io.github.maxigp0.openbook.domain.model.Transform,
        styleAlpha: Int,
        data: PageRenderData,
        width: Int,
        height: Int,
        alpha: Int
    ) {
        val bitmap = data.imageBitmaps[hash] ?: return
        val mapped = transform.map(frame)
        dest.set(
            mapped.left / data.pageSize.widthPt * width,
            mapped.top / data.pageSize.heightPt * height,
            mapped.right / data.pageSize.widthPt * width,
            mapped.bottom / data.pageSize.heightPt * height
        )
        paint.alpha = ((styleAlpha * alpha) / 255).coerceIn(0, 255)
        canvas.drawBitmap(bitmap, null, dest, paint)
    }
}
