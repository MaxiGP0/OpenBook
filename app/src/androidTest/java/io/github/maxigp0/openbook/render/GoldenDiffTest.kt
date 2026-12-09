package io.github.maxigp0.openbook.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GoldenDiffTest {
    @Test
    fun layerOrderMatchesGoldenWithinOnePercent() {
        compare("golden/page_layer_order.png", GoldenPages.layerOrder(targetContext()))
    }

    @Test
    fun highlighterMatchesGoldenWithinOnePercent() {
        compare("golden/page_highlighter.png", GoldenPages.highlighter(targetContext()))
    }

    private fun compare(asset: String, actual: Bitmap) {
        val stream = InstrumentationRegistry.getInstrumentation().context.assets.open(asset)
        val expected = BitmapFactory.decodeStream(stream) ?: error("golden not found: $asset")
        assertEquals(expected.width, actual.width)
        assertEquals(expected.height, actual.height)
        var different = 0
        val total = expected.width * expected.height
        for (y in 0 until expected.height) {
            for (x in 0 until expected.width) {
                val a = expected.getPixel(x, y)
                val b = actual.getPixel(x, y)
                val delta = maxOf(
                    kotlin.math.abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)),
                    kotlin.math.abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)),
                    kotlin.math.abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)),
                    kotlin.math.abs(android.graphics.Color.alpha(a) - android.graphics.Color.alpha(b))
                )
                if (delta > 8) different++
            }
        }
        val ratio = different.toFloat() / total
        assertTrue("golden diff ${(ratio * 100)}% > 1% for $asset", ratio <= 0.01f)
        expected.recycle()
        actual.recycle()
    }

    private fun targetContext(): android.content.Context =
        InstrumentationRegistry.getInstrumentation().targetContext
}
