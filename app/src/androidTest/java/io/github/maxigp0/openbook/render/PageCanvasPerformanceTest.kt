package io.github.maxigp0.openbook.render

import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.domain.model.Element
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.Point
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class PageCanvasPerformanceTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun hundredStrokePageFiveLayersStaysInUiBudget() {
        val data = pageData(pageIndex = 50, strokes = 100)
        val budget = BitmapBudget()
        val renderer = PageRenderer(context, budget)

        val samples = ArrayList<Long>(5)
        var full: PageRenderCache? = null
        repeat(5) {
            full?.recycle()
            val start = SystemClock.elapsedRealtime()
            full = renderer.buildFull(data, LayerId("l2"), 75)
            samples.add(SystemClock.elapsedRealtime() - start)
        }
        val cache = full ?: error("full cache")
        val flatStart = SystemClock.elapsedRealtime()
        val flat = renderer.buildFlat(data, 75) ?: error("flat cache")
        val flatMs = SystemClock.elapsedRealtime() - flatStart

        val composed = RenderFixtures.bitmap(cache.width, cache.height)
        val dest = android.graphics.RectF(0f, 0f, cache.width.toFloat(), cache.height.toFloat())
        val drawSamples = ArrayList<Long>(20)
        repeat(20) {
            val start = SystemClock.elapsedRealtime()
            val canvas = Canvas(composed)
            renderer.drawBelow(canvas, cache, dest)
            renderer.drawActive(canvas, cache, dest)
            renderer.drawActiveHighlighter(canvas, cache, data.pageSize, dest)
            renderer.drawAbove(canvas, cache, dest)
            drawSamples.add(SystemClock.elapsedRealtime() - start)
        }

        Log.i(
            "OpenBookPerf",
            "phase5 page100 full=${samples.joinToString(",")}ms flat=${flatMs}ms " +
                "composed=${drawSamples.joinToString(",")}ms " +
                "activePeak=${budget.peakBytes(BitmapBudget.Priority.Active) / (1024 * 1024)}MB " +
                "neighborPeak=${budget.peakBytes(BitmapBudget.Priority.Neighbor) / (1024 * 1024)}MB"
        )

        val p95 = samples.sorted()[4]
        assertTrue("full page build p95 must be <= 100 ms: ${samples}", p95 <= 100)
        assertTrue("flat page build must be <= 100 ms: $flatMs", flatMs <= 100)
        assertTrue("composed draw p95 must be <= 16 ms: ${drawSamples.sorted()[18]}", drawSamples.sorted()[18] <= 16)

        cache.recycle()
        flat.recycle()
        composed.recycle()
    }

    @Test
    fun tenThousandStrokesOnOnePageAreBackgroundWork() {
        val data = pageData(pageIndex = 0, strokes = 10_000)
        val budget = BitmapBudget()
        val renderer = PageRenderer(context, budget)
        val coldStart = SystemClock.elapsedRealtime()
        val cold = renderer.buildFull(data, LayerId("l2"), 75) ?: error("cold cache")
        val coldMs = SystemClock.elapsedRealtime() - coldStart
        cold.recycle()
        val warmStart = SystemClock.elapsedRealtime()
        val warm = renderer.buildFull(data, LayerId("l2"), 75) ?: error("warm cache")
        val warmMs = SystemClock.elapsedRealtime() - warmStart
        val flatStart = SystemClock.elapsedRealtime()
        val flat = renderer.buildFlat(data, 75) ?: error("flat cache")
        val flatMs = SystemClock.elapsedRealtime() - flatStart
        Log.i(
            "OpenBookPerf",
            "phase5 stress10k cold=${coldMs}ms warm=${warmMs}ms flat=${flatMs}ms " +
                "activePeak=${budget.peakBytes(BitmapBudget.Priority.Active) / (1024 * 1024)}MB"
        )
        assertTrue("stress build must finish as background work", coldMs < 3_000 && warmMs < 3_000)
        assertTrue("stress build must respect the bitmap budget", budget.peakBytes(BitmapBudget.Priority.Active) <= 72L * 1024 * 1024)
        warm.recycle()
        flat.recycle()
    }

    private fun pageData(pageIndex: Int, strokes: Int): PageRenderData {
        val pageId = PageId("p$pageIndex")
        val layers = (0 until 5).map { RenderFixtures.layer("l$it", it, pageId) }
        val elements = ArrayList<Element>(strokes)
        val random = Random(42 + pageIndex)
        for (index in 0 until strokes) {
            val x = 40f + random.nextFloat() * 500f
            val y = 40f + random.nextFloat() * 760f
            val points = (0 until 8).map { step ->
                Point(x + step * 3f, y + (step % 3) * 2f)
            }
            elements.add(
                RenderFixtures.stroke(
                    "s${pageIndex}_$index",
                    "l${index % 5}",
                    index,
                    points,
                    color = if (index % 5 == 2) Color.BLACK else Color.rgb(40, 60, 120),
                    widthPt = 2.2f,
                    pageId = pageId
                )
            )
        }
        return RenderFixtures.data(layers, elements, pageId = pageId)
    }
}
