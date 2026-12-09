package io.github.maxigp0.openbook.render

import android.graphics.Bitmap
import android.graphics.Color
import io.github.maxigp0.openbook.domain.model.AssetHash
import io.github.maxigp0.openbook.domain.model.Blend
import io.github.maxigp0.openbook.domain.model.Element
import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.Layer
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.model.Page
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.PaperTemplate
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.domain.model.Transform

object RenderFixtures {
    const val NOW = 1_000L

    fun page(id: String = "p1", paper: Int = Color.WHITE): Page = Page(
        id = PageId(id),
        notebookId = NotebookId("nb1"),
        position = 0,
        template = PaperTemplate.PLAIN,
        paperColor = paper,
        background = null,
        createdAt = NOW,
        updatedAt = NOW
    )

    fun notebook(pageSize: PageSize = PageSize.A4): Notebook = Notebook(
        id = NotebookId("nb1"),
        folderId = null,
        title = "Render",
        color = 0xFF1D4ED8.toInt(),
        cover = null,
        position = 0,
        defaultTemplate = PaperTemplate.PLAIN,
        pageSize = pageSize,
        createdAt = NOW,
        updatedAt = NOW
    )

    fun layer(
        id: String,
        position: Int,
        pageId: PageId = PageId("p1"),
        visible: Boolean = true,
        opacity: Float = 1f
    ): Layer = Layer(
        id = LayerId(id),
        pageId = pageId,
        position = position,
        name = id,
        visible = visible,
        opacity = opacity,
        createdAt = NOW,
        updatedAt = NOW
    )

    fun stroke(
        id: String,
        layerId: String,
        position: Int,
        points: List<Point>,
        color: Int = Color.BLACK,
        widthPt: Float = 40f,
        blend: Blend = Blend.SRC_OVER,
        alpha: Int = 255,
        pageId: PageId = PageId("p1")
    ): StrokeElement = StrokeElement(
        id = ElementId(id),
        pageId = pageId,
        layerId = LayerId(layerId),
        position = position,
        style = StrokeStyle(color, widthPt, alpha, blend),
        transform = Transform.IDENTITY,
        points = points,
        createdAt = NOW,
        updatedAt = NOW
    )

    fun line(
        id: String,
        layerId: String,
        position: Int,
        y: Float,
        color: Int,
        widthPt: Float = 60f,
        blend: Blend = Blend.SRC_OVER,
        alpha: Int = 255,
        fromX: Float = 60f,
        toX: Float = 540f,
        pageId: PageId = PageId("p1")
    ): StrokeElement = stroke(
        id,
        layerId,
        position,
        listOf(Point(fromX, y), Point((fromX + toX) / 2f, y), Point(toX, y)),
        color,
        widthPt,
        blend,
        alpha,
        pageId
    )

    fun data(
        layers: List<Layer>,
        elements: List<Element>,
        background: Bitmap? = null,
        paper: Int = Color.WHITE,
        pageId: PageId = PageId("p1")
    ): PageRenderData = PageRenderData(
        page = page(id = pageId.value, paper = paper),
        pageSize = PageSize.A4,
        layers = layers,
        elements = elements,
        background = background,
        imageBitmaps = emptyMap<AssetHash, Bitmap>(),
        version = 1L
    )

    fun bitmap(width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    fun pagePixelX(pageX: Float, width: Int): Int =
        (pageX / PageSize.A4.widthPt * width).toInt().coerceIn(0, width - 1)

    fun pagePixelY(pageY: Float, height: Int): Int =
        (pageY / PageSize.A4.heightPt * height).toInt().coerceIn(0, height - 1)
}
