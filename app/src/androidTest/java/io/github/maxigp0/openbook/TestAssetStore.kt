package io.github.maxigp0.openbook

import android.content.Context
import io.github.maxigp0.openbook.data.asset.AssetStore
import java.io.File
import java.util.UUID

class TestAssetStore(context: Context) {
    private val directory = File(context.cacheDir, "openbook-assets-test-${UUID.randomUUID()}")
    val store = AssetStore(directory)

    fun cleanup() {
        directory.deleteRecursively()
    }
}
