package io.github.maxigp0.openbook.render

import android.content.Context
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.TextElement

class TextLayoutRenderer(context: Context) {
    private val typeface: Typeface? = runCatching {
        Typeface.createFromAsset(context.assets, "fonts/NotoSans-Regular.ttf")
    }.getOrNull()
    private val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG)

    fun draw(
        canvas: Canvas,
        element: TextElement,
        pageSize: PageSize,
        width: Int,
        height: Int,
        alpha: Int
    ) {
        if (element.text.isEmpty()) return
        val mapped = element.transform.map(element.box)
        val left = mapped.left / pageSize.widthPt * width
        val top = mapped.top / pageSize.heightPt * height
        val maxWidth = (mapped.width / pageSize.widthPt * width).toInt().coerceAtLeast(1)
        paint.typeface = typeface
        paint.color = element.style.color
        paint.alpha = alpha.coerceIn(0, 255)
        paint.textSize = (element.style.sizePt / pageSize.widthPt * width).coerceAtLeast(1f)
        val layout = StaticLayout.Builder
            .obtain(element.text, 0, element.text.length, paint, maxWidth)
            .setAlignment(
                when (element.style.align) {
                    io.github.maxigp0.openbook.domain.model.TextAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
                    io.github.maxigp0.openbook.domain.model.TextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                    io.github.maxigp0.openbook.domain.model.TextAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                }
            )
            .build()
        val save = canvas.save()
        canvas.translate(left, top)
        layout.draw(canvas)
        canvas.restoreToCount(save)
    }
}
