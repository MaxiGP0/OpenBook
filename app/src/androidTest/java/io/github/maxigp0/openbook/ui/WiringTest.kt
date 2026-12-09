package io.github.maxigp0.openbook.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.AppContainer
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.ui.editor.EditorViewModel
import io.github.maxigp0.openbook.ui.library.LibraryViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class WiringTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "openbook-wiring-${UUID.randomUUID()}.db"
    private val container = AppContainer(
        context = context,
        databaseName = databaseName,
        assetsRoot = File(context.cacheDir, "wiring-assets-${UUID.randomUUID()}"),
        backupsDir = File(context.cacheDir, "wiring-backups-${UUID.randomUUID()}")
    )

    @After
    fun tearDown() {
        container.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun libraryCreatesFolderAndNotebook() = runBlocking {
        val viewModel = LibraryViewModel(container)
        awaitStep("library initial load") { !viewModel.state.value.loading }
        viewModel.createFolder("Estudio", 0xFF2456A6.toInt())
        awaitStep("folder created") { viewModel.state.value.folders.any { it.name == "Estudio" } }

        viewModel.selectFolder(viewModel.state.value.folders.first().id)
        awaitStep("folder selected") { !viewModel.state.value.loading }
        viewModel.createNotebook("Física", 0xFF0F766E.toInt())
        awaitStep("notebook created") {
            viewModel.state.value.notebooks.any { it.title == "Física" }
        }
        assertEquals(1, viewModel.state.value.folders.size)
        assertEquals(1, viewModel.state.value.notebooks.size)
        viewModel.close()
    }

    @Test
    fun editorCreatesInitialPageAndPersistsStroke() = runBlocking {
        val notebook = container.notebookService.createNotebook(
            folderId = null,
            title = "Wiring",
            color = 0xFF1D4ED8.toInt()
        ).getOrThrow()
        val editor = EditorViewModel(container)
        editor.openNotebook(notebook.id)
        awaitStep("editor loaded") { !editor.state.value.loading && editor.state.value.pages.isNotEmpty() }
        val page = editor.state.value.pages.first()
        val layer = editor.state.value.layers[page.id]?.first() ?: error("layer")
        assertEquals(5, editor.state.value.layers[page.id]?.size ?: 0)

        val stroke = editor.createStroke(
            pageId = page.id,
            layerId = layer.id,
            points = listOf(Point(100f, 100f), Point(140f, 120f), Point(180f, 110f)),
            style = StrokeStyle(0xFF1A1A24.toInt(), 2.2f)
        )
        awaitStep("stroke persisted") {
            container.transactionRunner.countElements(page.id) > 0
        }
        assertTrue(stroke.points.size == 3)

        editor.undo()
        awaitStep("stroke undone") { container.transactionRunner.countElements(page.id) == 0 }
        editor.close()
    }

    @Test
    fun pageManagerAddsAndMovesPages() = runBlocking {
        val notebook = container.notebookService.createNotebook(
            folderId = null,
            title = "Páginas",
            color = 0xFFB45309.toInt()
        ).getOrThrow()
        val editor = EditorViewModel(container)
        editor.openNotebook(notebook.id)
        awaitStep("page manager loaded") { !editor.state.value.loading && editor.state.value.pages.size == 1 }
        editor.addPage()
        awaitStep("page added") { editor.state.value.pages.size == 2 }
        val movedPage = editor.state.value.pages.last().id
        editor.movePage(1, -1)
        awaitStep("page moved") { editor.state.value.pages.first().id == movedPage }
        editor.deletePage(1)
        awaitStep("page deleted") { editor.state.value.pages.size == 1 }
        editor.close()
    }

    @Test
    fun editorErasesStrokeAndInsertsText() = runBlocking {
        val notebook = container.notebookService.createNotebook(
            folderId = null,
            title = "Herramientas",
            color = 0xFF6D28D9.toInt()
        ).getOrThrow()
        val editor = EditorViewModel(container)
        editor.openNotebook(notebook.id)
        awaitStep("tools editor loaded") { !editor.state.value.loading && editor.state.value.pages.isNotEmpty() }
        val page = editor.state.value.pages.first()
        val layer = editor.state.value.layers[page.id]?.first() ?: error("layer")
        editor.createStroke(
            page.id, layer.id,
            listOf(Point(100f, 100f), Point(140f, 120f), Point(180f, 110f)),
            StrokeStyle(0xFF1A1A24.toInt(), 2.2f)
        )
        awaitStep("erase stroke persisted") { container.transactionRunner.countElements(page.id) == 1 }
        val erased = editor.erase(page.id, listOf(Point(120f, 115f)), 12f)
        assertEquals(1, erased)
        awaitStep("erase committed") { container.transactionRunner.countElements(page.id) == 0 }

        editor.addText(page.id, "Hola OpenBook")
        awaitStep("text inserted") { container.transactionRunner.countElements(page.id) == 1 }
        editor.close()
    }

    private suspend fun awaitStep(label: String, condition: suspend () -> Boolean) {
        try {
            withTimeout(30_000) {
                while (!condition()) delay(25)
            }
        } catch (t: Throwable) {
            throw AssertionError("timeout: $label", t)
        }
    }
}
