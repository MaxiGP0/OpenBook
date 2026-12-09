package io.github.maxigp0.openbook.render

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class GoldenExportTest {
    @Test
    fun writesGoldenPagesToExternalFiles() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.getExternalFilesDir(null), "golden")
        directory.mkdirs()
        val highlighter = GoldenPages.highlighter(context)
        val layerOrder = GoldenPages.layerOrder(context)
        val highlighterFile = File(directory, "page_highlighter.png")
        val layerFile = File(directory, "page_layer_order.png")
        highlighterFile.outputStream().use { highlighter.compress(Bitmap.CompressFormat.PNG, 100, it) }
        layerFile.outputStream().use { layerOrder.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(highlighterFile.length() > 0)
        assertTrue(layerFile.length() > 0)
        highlighter.recycle()
        layerOrder.recycle()
    }
}
