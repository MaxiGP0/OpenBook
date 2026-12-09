package io.github.maxigp0.openbook.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.domain.command.Command
import io.github.maxigp0.openbook.domain.model.Element
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.NotebookDocument
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.Selection
import io.github.maxigp0.openbook.domain.model.SentinelPage
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.domain.model.Tool
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageCanvasViewTest {
    @Test
    fun penStrokeIsCommittedAndPaintedIntoActiveCache() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val pages = (1..3).map { RenderFixtures.page("p$it") }
        val document = NotebookDocument(
            notebook = RenderFixtures.notebook(),
            pages = pages.associateBy { it.id },
            pageOrder = pages.map { it.id },
            sentinel = SentinelPage(io.github.maxigp0.openbook.domain.model.PaperTemplate.PLAIN, Color.WHITE)
        )
        val controller = FakeController(document)
        val view = PageCanvasView(context)
        view.asyncRendering = false
        view.setController(controller)
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(800, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(1280, android.view.View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, 800, 1280)

        val first = Bitmap.createBitmap(800, 1280, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(first))
        assertTrue("active page must have a full cache", view.cacheEntries() > 0)

        val down = event(MotionEvent.ACTION_DOWN, 400f, 556f)
        val move = event(MotionEvent.ACTION_MOVE, 410f, 560f)
        val up = event(MotionEvent.ACTION_UP, 420f, 562f)
        assertTrue(view.dispatchTouchEvent(down))
        assertTrue(view.dispatchTouchEvent(move))
        assertTrue(view.dispatchTouchEvent(up))
        assertEquals(1, controller.commits)
        assertEquals(1, controller.elements.size)

        val second = Bitmap.createBitmap(800, 1280, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(second))
        val pageRect = android.graphics.RectF()
        pageRect.setEmpty()
        val cache = view.cacheEntries()
        assertTrue("cache survives append-only commit: $cache", cache > 0)
        val ink = second.getPixel(410, 560)
        assertTrue(
            "committed stroke must be visible: ${Integer.toHexString(ink)}",
            Color.red(ink) < 120 && Color.green(ink) < 120 && Color.blue(ink) < 120
        )

        first.recycle()
        second.recycle()
        down.recycle()
        move.recycle()
        up.recycle()
    }

    private fun event(action: Int, x: Float, y: Float): MotionEvent {
        val properties = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        )
        val coords = arrayOf(
            MotionEvent.PointerCoords().apply {
                this.x = x
                this.y = y
                pressure = 1f
                size = 0.01f
            }
        )
        return MotionEvent.obtain(
            0L,
            0L,
            action,
            1,
            properties,
            coords,
            0,
            0,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0
        )
    }

    private class FakeController(document: NotebookDocument) : EditorController {
        private val mutableSelection = MutableStateFlow(Selection())
        override val selection: StateFlow<Selection> = mutableSelection
        override var document: NotebookDocument? = document
            private set
        override var activePageId: PageId? = document.pageOrder.first()
            private set
        override var activeLayerId: LayerId? = LayerId("active")
        override val stylusCalibration: io.github.maxigp0.openbook.domain.model.StylusCalibration? = null
        override var palmFilterEnabled: Boolean = true
        private var currentTool: Tool = Tool.PEN
        override val tool: Tool get() = currentTool
        val elements = ArrayList<Element>()
        var commits = 0

        override fun setDocument(document: NotebookDocument) {
            this.document = document
            activePageId = document.pageOrder.firstOrNull()
        }

        override fun setTool(tool: Tool) {
            currentTool = tool
        }

        override fun setActiveLayer(layerId: LayerId) {
            activeLayerId = layerId
        }

        override fun requestPage(pageId: PageId) {
            activePageId = pageId
        }

        override suspend fun submit(command: Command): Result<Unit> = Result.success(Unit)

        override fun pageData(pageId: PageId): PageRenderData? {
            val page = document?.page(pageId) ?: return null
            return PageRenderData(
                page = page,
                pageSize = document!!.notebook.pageSize,
                layers = listOf(
                    RenderFixtures.layer("below", 0, pageId),
                    RenderFixtures.layer("active", 1, pageId)
                ),
                elements = elements.filter { it.pageId == pageId },
                version = commits.toLong()
            )
        }

        override fun erase(pageId: PageId, points: List<Point>, radiusPt: Float): Int = 0

        override fun commitStroke(
            pageId: PageId,
            layerId: LayerId,
            points: List<Point>,
            style: StrokeStyle
        ): StrokeElement {
            commits++
            val stroke = StrokeElement(
                id = io.github.maxigp0.openbook.domain.model.ElementId("e$commits"),
                pageId = pageId,
                layerId = layerId,
                position = elements.size,
                style = style,
                transform = io.github.maxigp0.openbook.domain.model.Transform.IDENTITY,
                points = points,
                createdAt = RenderFixtures.NOW,
                updatedAt = RenderFixtures.NOW
            )
            elements.add(stroke)
            return stroke
        }
    }
}
