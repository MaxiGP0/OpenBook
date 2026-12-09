package io.github.maxigp0.openbook.pdf

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.maxigp0.openbook.app.service.PdfImportService
import io.github.maxigp0.openbook.data.asset.AssetStore
import io.github.maxigp0.openbook.data.backup.Checksums
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PdfRenderTest {
    private val targetContext: Context =
        InstrumentationRegistry.getInstrumentation().targetContext
    private val testContext: Context =
        InstrumentationRegistry.getInstrumentation().context

    @Test
    fun opensSampleAndReportsPageSizes() {
        runBlocking {
            val document = MuPdfDocument.open(fixture("sample.pdf")).getOrThrow()
            try {
                assertEquals(4, document.pageCount)

                val a4 = document.pageInfo(0)!!
                assertEquals(595f, a4.widthPt, 3f)
                assertEquals(842f, a4.heightPt, 3f)
                assertTrue(a4.isSupported)

                val a4Rotated = document.pageInfo(1)!!
                assertEquals(842f, a4Rotated.widthPt, 3f)
                assertEquals(595f, a4Rotated.heightPt, 3f)

                val letter = document.pageInfo(2)!!
                assertEquals(612f, letter.widthPt, 3f)
                assertEquals(792f, letter.heightPt, 3f)

                val letterRotated = document.pageInfo(3)!!
                assertEquals(612f, letterRotated.widthPt, 3f)
                assertEquals(792f, letterRotated.heightPt, 3f)
            } finally {
                document.close()
            }
        }
    }

    @Test
    fun rendersPageAt1xAnd2xAndCrops() {
        runBlocking {
            val document = MuPdfDocument.open(fixture("sample.pdf")).getOrThrow()
            try {
                val oneX = document.renderPage(0, 100).getOrThrow()
                assertEquals(800, oneX.width)
                assertEquals(1132.0, oneX.height.toDouble(), 2.0)
                val nonTransparent = (0 until oneX.width step 50).any { x ->
                    (0 until oneX.height step 50).any { y -> oneX.getPixel(x, y) != 0 }
                }
                assertTrue("rendered page is empty", nonTransparent)
                oneX.recycle()

                val twoX = document.renderPage(0, 200).getOrThrow()
                assertEquals(1600, twoX.width)
                assertEquals(2264.0, twoX.height.toDouble(), 2.0)
                twoX.recycle()

                val crop = io.github.maxigp0.openbook.domain.model.PdfCrop(
                    left = 0f,
                    top = 0f,
                    right = 100f,
                    bottom = 50f,
                    rotation = 0
                )
                val cropped = document.renderPage(0, 100, crop).getOrThrow()
                assertEquals(134.0, cropped.width.toDouble(), 2.0)
                assertEquals(67.0, cropped.height.toDouble(), 2.0)
                cropped.recycle()
            } finally {
                document.close()
            }
        }
    }

    @Test
    fun rejectsHostilePageCount() {
        runBlocking {
            val result = MuPdfDocument.open(fixture("hostile.pdf"))
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is PdfError.TooManyPages)
        }
    }

    @Test
    fun rejectsOversizedPage() {
        runBlocking {
            val result = MuPdfDocument.open(fixture("hostile.pdf"), maxPages = 1_000)
            assertTrue(result.isFailure)
            val error = result.exceptionOrNull()
            assertTrue("expected PageTooLarge, got $error", error is PdfError.PageTooLarge)
        }
    }

    @Test
    fun importsPdfWithoutTouchingOriginal() {
        runBlocking {
            val original = fixture("sample.pdf")
            val before = Checksums.sha256(original)
            val assetDir = File(targetContext.cacheDir, "pdf-assets-${UUID.randomUUID()}")
            val store = AssetStore(assetDir)
            try {
                val service = PdfImportService(store)
                val input = original.inputStream()
                val imported = try {
                    service.import(input).getOrThrow()
                } finally {
                    input.close()
                }
                assertEquals(4, imported.pageCount)
                assertEquals(before, imported.assetHash.value)
                assertTrue(store.verify(imported.assetHash))
                assertNotNull(store.resolve(imported.assetHash))
                assertEquals(before, Checksums.sha256(original))
            } finally {
                assetDir.deleteRecursively()
            }
        }
    }

    private fun fixture(name: String): File {
        val directory = File(targetContext.cacheDir, "pdf-fixtures").apply { mkdirs() }
        val file = File(directory, name)
        testContext.assets.open("fixtures/$name").use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        return file
    }
}
