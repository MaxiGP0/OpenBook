package io.github.maxigp0.openbook.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.domain.model.Blend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageCanvasRenderTest {
    private val scale = 75

    @Test
    fun belowActiveAboveKeepMiddleLayerSeparate() {
        val layers = listOf(
            RenderFixtures.layer("below", 0),
            RenderFixtures.layer("active", 1),
            RenderFixtures.layer("above", 2)
        )
        val red = RenderFixtures.line("red", "below", 0, y = 400f, color = Color.RED)
        val green = RenderFixtures.line(
            "green", "active", 0, y = 400f, color = Color.GREEN,
            fromX = 200f, toX = 400f
        )
        val blue = RenderFixtures.line(
            "blue", "above", 0, y = 400f, color = Color.BLUE,
            fromX = 280f, toX = 360f
        )
        val data = RenderFixtures.data(layers, listOf(red, green, blue))
        val budget = BitmapBudget()
        val renderer = PageRenderer(
            androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            budget
        )
        val cache = renderer.buildFull(data, activeLayerId = io.github.maxigp0.openbook.domain.model.LayerId("active"), scalePercent = scale)
            ?: error("cache")

        val y = RenderFixtures.pagePixelY(400f, cache.height)
        fun belowPixel(x: Float) = cache.below!!.getPixel(RenderFixtures.pagePixelX(x, cache.width), y)
        fun activePixel(x: Float) = cache.active!!.getPixel(RenderFixtures.pagePixelX(x, cache.width), y)
        fun abovePixel(x: Float) = cache.above!!.getPixel(RenderFixtures.pagePixelX(x, cache.width), y)

        assertColor(red.style.color, belowPixel(150f))
        assertEquals(0, Color.alpha(activePixel(150f)))
        assertEquals(0, Color.alpha(abovePixel(150f)))

        assertColor(green.style.color, activePixel(220f))
        assertColor(red.style.color, belowPixel(220f))
        assertEquals(0, Color.alpha(abovePixel(220f)))

        assertColor(red.style.color, belowPixel(300f))
        assertColor(green.style.color, activePixel(300f))
        assertColor(blue.style.color, abovePixel(300f))

        assertColor(blue.style.color, abovePixel(320f))
        assertColor(red.style.color, belowPixel(320f))
        assertColor(green.style.color, activePixel(320f))

        val composed = RenderFixtures.bitmap(cache.width, cache.height)
        val dest = RectF(0f, 0f, cache.width.toFloat(), cache.height.toFloat())
        val canvas = Canvas(composed)
        renderer.drawBelow(canvas, cache, dest)
        renderer.drawActive(canvas, cache, dest)
        renderer.drawActiveHighlighter(canvas, cache, data.pageSize, dest)
        renderer.drawAbove(canvas, cache, dest)

        assertColor(Color.RED, composed.getPixel(RenderFixtures.pagePixelX(150f, cache.width), y))
        assertColor(Color.GREEN, composed.getPixel(RenderFixtures.pagePixelX(220f, cache.width), y))
        assertColor(Color.BLUE, composed.getPixel(RenderFixtures.pagePixelX(320f, cache.width), y))

        cache.recycle()
        composed.recycle()
        assertEquals(0L, budget.usedBytes(BitmapBudget.Priority.Neighbor))
        assertEquals(0L, budget.usedBytes(BitmapBudget.Priority.Active))
    }

    @Test
    fun highlighterMultipliesWithPdfBackdropAndStaysOutOfActiveCache() {
        val layers = listOf(
            RenderFixtures.layer("below", 0),
            RenderFixtures.layer("active", 1)
        )
        val background = RenderFixtures.bitmap(600, 849)
        background.eraseColor(Color.WHITE)
        val black = Paint().apply { color = Color.BLACK }
        Canvas(background).drawRect(0f, 0f, 300f, 849f, black)
        val highlighter = RenderFixtures.line(
            "hl", "active", 0, y = 400f,
            color = 0xFFF7D154.toInt(), widthPt = 40f,
            blend = Blend.MULTIPLY, alpha = 128
        )
        val data = RenderFixtures.data(layers, listOf(highlighter), background = background)
        val budget = BitmapBudget()
        val renderer = PageRenderer(
            androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            budget
        )
        val cache = renderer.buildFull(data, activeLayerId = io.github.maxigp0.openbook.domain.model.LayerId("active"), scalePercent = scale)
            ?: error("cache")

        val y = RenderFixtures.pagePixelY(400f, cache.height)
        assertEquals(
            0,
            Color.alpha(cache.active!!.getPixel(RenderFixtures.pagePixelX(400f, cache.width), y))
        )

        val composed = RenderFixtures.bitmap(cache.width, cache.height)
        val dest = RectF(0f, 0f, cache.width.toFloat(), cache.height.toFloat())
        val canvas = Canvas(composed)
        renderer.drawBelow(canvas, cache, dest)
        val belowSample = composed.getPixel(RenderFixtures.pagePixelX(450f, cache.width), y)
        renderer.drawActive(canvas, cache, dest)
        val activeSample = composed.getPixel(RenderFixtures.pagePixelX(450f, cache.width), y)
        renderer.drawActiveHighlighter(canvas, cache, data.pageSize, dest)
        val afterHighlighter = composed.getPixel(RenderFixtures.pagePixelX(450f, cache.width), y)
        val manual = Paint().apply {
            color = 0xFFF7D154.toInt()
            alpha = 128
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.MULTIPLY)
        }
        canvas.drawRect(0f, 700f, 100f, 760f, manual)
        val manualPixel = composed.getPixel(50, 730)
        android.util.Log.i(
            "OpenBookRender",
            "below=${Integer.toHexString(belowSample)} activeDrawn=${Integer.toHexString(activeSample)} " +
                "afterHighlighter=${Integer.toHexString(afterHighlighter)} manual=${Integer.toHexString(manualPixel)} " +
                "belowBitmap=${Integer.toHexString(cache.below!!.getPixel(RenderFixtures.pagePixelX(450f, cache.width), y))} " +
                "highlighter=${cache.activeHighlighter.size} opacity=${cache.activeLayerOpacity}"
        )

        val overBlack = composed.getPixel(RenderFixtures.pagePixelX(150f, cache.width), y)
        val overWhite = composed.getPixel(RenderFixtures.pagePixelX(450f, cache.width), y)
        assertTrue("black must stay black: ${Integer.toHexString(overBlack)}", Color.red(overBlack) <= 20 && Color.green(overBlack) <= 20 && Color.blue(overBlack) <= 20)
        assertTrue("white must be yellow-tinted: ${Integer.toHexString(overWhite)}", Color.red(overWhite) > 220)
        assertTrue("white must be yellow-tinted: ${Integer.toHexString(overWhite)}", Color.green(overWhite) > 200)
        assertTrue("blue must drop under multiply: ${Integer.toHexString(overWhite)}", Color.blue(overWhite) in 100..210)

        cache.recycle()
        composed.recycle()
        background.recycle()
        assertEquals(0L, budget.usedBytes(BitmapBudget.Priority.Active))
    }

    @Test
    fun appendedStrokeLandsOnActiveCacheWithoutRebuild() {
        val layers = listOf(
            RenderFixtures.layer("below", 0),
            RenderFixtures.layer("active", 1)
        )
        val data = RenderFixtures.data(layers, emptyList())
        val budget = BitmapBudget()
        val renderer = PageRenderer(
            androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            budget
        )
        val cache = renderer.buildFull(data, activeLayerId = io.github.maxigp0.openbook.domain.model.LayerId("active"), scalePercent = scale)
            ?: error("cache")
        val stroke = RenderFixtures.line("s", "active", 0, y = 300f, color = Color.MAGENTA)
        renderer.appendStroke(cache, stroke, data.pageSize, 1f)
        assertColor(
            Color.MAGENTA,
            cache.active!!.getPixel(
                RenderFixtures.pagePixelX(300f, cache.width),
                RenderFixtures.pagePixelY(300f, cache.height)
            )
        )
        assertEquals(PageRenderCache.Mode.FULL, cache.mode)
        cache.recycle()
    }

    @Test
    fun multiplyPaintOnOpaqueBitmapStaysOpaque() {
        val bitmap = RenderFixtures.bitmap(100, 100)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint().apply {
            color = 0xFFF7D154.toInt()
            alpha = 128
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                blendMode = android.graphics.BlendMode.MULTIPLY
            } else {
                xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.MULTIPLY)
            }
        }
        canvas.drawRect(0f, 0f, 100f, 100f, paint)
        val pixel = bitmap.getPixel(50, 50)
        android.util.Log.i(
            "OpenBookRender",
            "manualIsolated=${Integer.toHexString(pixel)} alpha=${Color.alpha(pixel)}"
        )
        assertTrue("multiply must keep destination alpha: ${Integer.toHexString(pixel)}", Color.alpha(pixel) == 255)
        assertTrue("multiply must darken blue: ${Integer.toHexString(pixel)}", Color.blue(pixel) < 220)
        bitmap.recycle()
    }

    private fun assertColor(expected: Int, actual: Int) {
        assertEquals(
            "expected ${Integer.toHexString(expected)} got ${Integer.toHexString(actual)}",
            expected.toLong(),
            actual.toLong()
        )
    }
}
