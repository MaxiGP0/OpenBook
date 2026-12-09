package io.github.maxigp0.openbook.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.data.db.MetaDao
import io.github.maxigp0.openbook.data.db.OpenBookDatabase
import io.github.maxigp0.openbook.data.db.TransactionRunner
import io.github.maxigp0.openbook.domain.model.DraftStroke
import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.Folder
import io.github.maxigp0.openbook.domain.model.FolderId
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
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.platform.app.InstrumentationRegistry

@RunWith(AndroidJUnit4::class)
class KillWriterTest {
    @Test
    fun writesConfirmedAndDraftAndLeavesUnclean() {
        assumeTrue(enabled())
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(KILL_DB)
        val helper = OpenBookDatabase(context, KILL_DB)
        val runner = TransactionRunner(helper)
        runBlocking {
            val folder = Folder(FolderId("f1"), "Folder", 0, 0, 1, 1)
            val notebook = Notebook(
                NotebookId("nb1"), folder.id, "Notebook", 0, null, 0,
                PaperTemplate.RULED, PageSize.A4, 1, 1
            )
            val page = Page(
                PageId("p1"), notebook.id, 0, PaperTemplate.RULED,
                0xFFFFFBF0.toInt(), null, 1, 1
            )
            val layer = Layer(LayerId("l1"), page.id, 0, "Layer", true, 1f, 1, 1)
            val stroke = StrokeElement(
                ElementId("confirmed"), page.id, layer.id, 0,
                StrokeStyle(0xFF000000.toInt(), 2f), Transform.IDENTITY,
                listOf(Point(1f, 1f), Point(2f, 2f)), 1, 1
            )
            val draft = DraftStroke(
                "draft", page.id, layer.id, 1, 1, Transform.IDENTITY,
                listOf(Point(3f, 3f), Point(4f, 4f)),
                StrokeStyle(0xFF000000.toInt(), 2f), 1, 1
            )
            runner.transaction {
                insertFolder(folder)
                insertNotebook(notebook)
                insertPage(page)
                insertLayer(layer)
                insertElement(stroke)
                insertDraft(draft)
                setMeta("clean_exit", "0")
            }
        }
        helper.close()
    }

    private fun enabled(): Boolean =
        InstrumentationRegistry.getArguments().getString(ARG) == "true"

    companion object {
        const val KILL_DB = "openbook-kill-test.db"
        const val ARG = "killOrchestration"
    }
}
