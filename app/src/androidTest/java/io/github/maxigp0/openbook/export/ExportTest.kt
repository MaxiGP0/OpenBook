package io.github.maxigp0.openbook.export

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.AppContainer
import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.Layer
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.domain.model.Page
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.PaperTemplate
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.domain.model.Transform
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class ExportTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "openbook-export-${UUID.randomUUID()}.db"
    private val assets = File(context.cacheDir, "export-assets-${UUID.randomUUID()}")
    private val backups = File(context.cacheDir, "export-backups-${UUID.randomUUID()}")
    private val container = AppContainer(context, databaseName, assets, backups)

    @After
    fun tearDown() {
        container.close()
        context.deleteDatabase(databaseName)
        assets.deleteRecursively()
        backups.deleteRecursively()
    }

    @Test
    fun pngPdfAndSupportBundleAreValid() = runBlocking {
        container.diagnosticsLog.append("test", "export start")
        val notebook = container.notebookService.createNotebook(
            folderId = null,
            title = "Export",
            color = 0xFF2456A6.toInt()
        ).getOrThrow()
        val pageId = PageId(UUID.randomUUID().toString())
        val visible = Layer(
            id = LayerId(UUID.randomUUID().toString()),
            pageId = pageId,
            position = 0,
            name = "Capa 1",
            visible = true,
            opacity = 1f,
            createdAt = 1L,
            updatedAt = 1L
        )
        val hidden = visible.copy(
            id = LayerId(UUID.randomUUID().toString()),
            position = 1,
            name = "Oculta",
            visible = false
        )
        val page = Page(
            id = pageId,
            notebookId = notebook.id,
            position = 0,
            template = PaperTemplate.PLAIN,
            paperColor = 0xFFFFFBF0.toInt(),
            background = null,
            createdAt = 1L,
            updatedAt = 1L
        )
        val stroke = StrokeElement(
            id = ElementId(UUID.randomUUID().toString()),
            pageId = pageId,
            layerId = visible.id,
            position = 0,
            style = StrokeStyle(Color.BLACK, 8f),
            transform = Transform.IDENTITY,
            points = listOf(Point(100f, 200f), Point(300f, 200f), Point(500f, 200f)),
            createdAt = 1L,
            updatedAt = 1L
        )
        val hiddenStroke = stroke.copy(
            id = ElementId(UUID.randomUUID().toString()),
            layerId = hidden.id,
            style = StrokeStyle(Color.RED, 40f),
            points = listOf(Point(100f, 400f), Point(500f, 400f))
        )
        container.transactionRunner.transaction {
            insertPage(page)
            setPageOrder(notebook.id, listOf(pageId))
            insertLayer(visible)
            insertLayer(hidden)
            insertElement(stroke)
            insertElement(hiddenStroke)
        }

        val png = container.exportService.exportPagePng(pageId).getOrThrow()
        val pngFile = File(png.path)
        assertTrue(pngFile.isFile && pngFile.length() > 0)
        assertEquals("content", container.exportService.shareUri(png.path).scheme)
        val bitmap = BitmapFactory.decodeFile(pngFile.path) ?: error("PNG decode failed")
        assertEquals(1654, bitmap.width)
        assertEquals(2339, bitmap.height)
        val visiblePixel = bitmap.getPixel(500, 555)
        val hiddenPixel = bitmap.getPixel(300, 1110)
        assertTrue("visible stroke must render", Color.red(visiblePixel) < 120)
        assertFalse(
            "hidden layer must be excluded: ${Integer.toHexString(hiddenPixel)}",
            Color.red(hiddenPixel) > 200 && Color.green(hiddenPixel) < 100
        )
        bitmap.recycle()

        val pdf = container.exportService.exportNotebookPdf(notebook.id).getOrThrow()
        val bytes = File(pdf.path).readBytes()
        assertTrue(bytes.size > 100)
        assertEquals("%PDF", bytes.copyOfRange(0, 4).toString(Charsets.US_ASCII))

        val bundle = container.supportBundle.create().getOrThrow()
        ZipFile(bundle).use { zip ->
            assertTrue(zip.getEntry("manifest.json") != null)
            assertTrue(zip.getEntry("counters.json") != null)
            assertTrue(zip.getEntry("logs.txt") != null)
            assertTrue(zip.getEntry("calibration.txt") != null)
            assertTrue(zip.getEntry("crash.txt") != null)
            assertTrue(zip.getEntry("schema.txt") != null)
        }
        pngFile.delete()
        File(pdf.path).delete()
        bundle.delete()
        Unit
    }
}
