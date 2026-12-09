package io.github.maxigp0.openbook.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import io.github.maxigp0.openbook.domain.model.Blend
import io.github.maxigp0.openbook.domain.model.Layer
import io.github.maxigp0.openbook.domain.model.LayerId

/**
 * Deterministic pages shared by the golden writer and the golden diff test.
 * They cover layer order, active-layer isolation and multiply highlighter over
 * a PDF-like backdrop.
 */
object GoldenPages {
    const val WIDTH = 600
    const val HEIGHT = 849

    fun highlighter(context: Context): Bitmap {
        val background = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        background.eraseColor(Color.WHITE)
        val ink = Paint().apply { color = Color.rgb(24, 28, 36) }
        val text = Canvas(background)
        for (row in 0 until 12) {
            text.drawRect(40f, 55f + row * 40f, 280f, 67f + row * 40f, ink)
            text.drawRect(330f, 55f + row * 40f, 560f, 67f + row * 40f, ink)
        }
        val layers = listOf(
            RenderFixtures.layer("pdf", 0),
            RenderFixtures.layer("active", 1)
        )
        val highlighter = RenderFixtures.line(
            "hl", "active", 0, y = 300f,
            color = 0xFFF7D154.toInt(), widthPt = 42f,
            blend = Blend.MULTIPLY, alpha = 128,
            fromX = 90f, toX = 520f
        )
        val pen = RenderFixtures.line(
            "pen", "active", 1, y = 470f,
            color = 0xFF2456C7.toInt(), widthPt = 3.2f,
            fromX = 110f, toX = 500f
        )
        val data = RenderFixtures.data(layers, listOf(highlighter, pen), background = background)
        val budget = BitmapBudget()
        val renderer = PageRenderer(context, budget)
        val cache = renderer.buildFull(data, LayerId("active"), 75) ?: error("golden cache")
        val output = Bitmap.createBitmap(cache.width, cache.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val dest = RectF(0f, 0f, cache.width.toFloat(), cache.height.toFloat())
        renderer.drawBelow(canvas, cache, dest)
        renderer.drawActive(canvas, cache, dest)
        renderer.drawActiveHighlighter(canvas, cache, data.pageSize, dest)
        renderer.drawAbove(canvas, cache, dest)
        cache.recycle()
        background.recycle()
        return output
    }

    fun layerOrder(context: Context): Bitmap {
        val layers = (0 until 5).map { RenderFixtures.layer("l$it", it) }
        val colors = intArrayOf(
            0xFFD64545.toInt(),
            0xFFE38B2C.toInt(),
            0xFF2A9D5C.toInt(),
            0xFF2F6FDB.toInt(),
            0xFF7A4FD1.toInt()
        )
        val elements = layers.mapIndexed { index, layer ->
            RenderFixtures.line(
                "band$index", layer.id.value, index,
                y = 420f,
                color = colors[index],
                widthPt = 56f,
                fromX = 50f + index * 24f,
                toX = 250f + index * 80f
            )
        }
        val highlighter = RenderFixtures.line(
            "hl", "l2", 5, y = 300f,
            color = 0xFFFFE066.toInt(), widthPt = 34f,
            blend = Blend.MULTIPLY, alpha = 128,
            fromX = 120f, toX = 500f
        )
        val data = RenderFixtures.data(layers, elements + highlighter)
        val budget = BitmapBudget()
        val renderer = PageRenderer(context, budget)
        val cache = renderer.buildFull(data, LayerId("l2"), 75) ?: error("golden cache")
        val output = Bitmap.createBitmap(cache.width, cache.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val dest = RectF(0f, 0f, cache.width.toFloat(), cache.height.toFloat())
        renderer.drawBelow(canvas, cache, dest)
        renderer.drawActive(canvas, cache, dest)
        renderer.drawActiveHighlighter(canvas, cache, data.pageSize, dest)
        renderer.drawAbove(canvas, cache, dest)
        cache.recycle()
        return output
    }
}
