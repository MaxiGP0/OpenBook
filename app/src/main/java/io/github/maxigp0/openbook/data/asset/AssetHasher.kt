package io.github.maxigp0.openbook.data.asset

import io.github.maxigp0.openbook.data.backup.Checksums
import io.github.maxigp0.openbook.domain.model.AssetHash
import java.io.File
import java.io.InputStream

object AssetHasher {
    fun sha256(input: InputStream): AssetHash = AssetHash(Checksums.sha256(input))

    fun sha256(file: File): AssetHash = AssetHash(Checksums.sha256(file))
}
