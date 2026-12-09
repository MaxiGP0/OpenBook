package io.github.maxigp0.openbook.data

import io.github.maxigp0.openbook.data.asset.AssetStore
import io.github.maxigp0.openbook.domain.model.AssetHash
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

class AssetStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun importsContentAddressedFileAndDeduplicates() = runTest {
        val root = File(temp.root, "assets")
        val store = AssetStore(root)
        val bytes = "hello asset".toByteArray()

        val first = store.import(ByteArrayInputStream(bytes), "text/plain")
        val second = store.import(ByteArrayInputStream(bytes), "text/plain")

        assertEquals(first, second)
        assertTrue(store.exists(first))
        assertTrue(store.verify(first))
        assertEquals(1, store.allAssets().size)
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad".length,
            first.value.length
        )
    }

    @Test
    fun gcKeepsReferencedAndDeletesUnreferenced() = runTest {
        val root = File(temp.root, "assets")
        var referenced = emptySet<AssetHash>()
        val store = AssetStore(root) { referenced }
        val keep = store.import(ByteArrayInputStream("keep".toByteArray()), "text/plain")
        val drop = store.import(ByteArrayInputStream("drop".toByteArray()), "text/plain")

        referenced = setOf(keep)
        store.gc()
        assertTrue(store.exists(keep))
        assertFalse(store.exists(drop))

        referenced = emptySet()
        store.gc()
        assertFalse(store.exists(keep))
    }
}
