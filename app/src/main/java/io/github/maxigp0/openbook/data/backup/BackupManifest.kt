package io.github.maxigp0.openbook.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupAsset(
    val hash: String,
    val mime: String,
    val byteSize: Long,
    val sha256: String
)

@Serializable
data class BackupNotebook(
    val id: String,
    val title: String,
    val folderId: String? = null,
    val pageCount: Int = 0
)

@Serializable
data class BackupCounts(
    val notebooks: Int = 0,
    val pages: Int = 0,
    val layers: Int = 0,
    val elements: Int = 0,
    val assets: Int = 0
)

@Serializable
data class BackupManifest(
    val formatVersion: Int = FORMAT_VERSION,
    val schemaVersion: Int,
    val appBuild: String,
    val createdAt: Long,
    val notebooks: List<BackupNotebook> = emptyList(),
    val assets: List<BackupAsset> = emptyList(),
    val counts: BackupCounts = BackupCounts()
) {
    fun validate(currentSchemaVersion: Int): Result<Unit> {
        if (formatVersion > FORMAT_VERSION) {
            return Result.failure(
                IllegalArgumentException(
                    "Backup format v$formatVersion is newer than supported v$FORMAT_VERSION"
                )
            )
        }
        if (schemaVersion > currentSchemaVersion) {
            return Result.failure(
                IllegalArgumentException(
                    "Backup schema v$schemaVersion is newer than app schema v$currentSchemaVersion"
                )
            )
        }
        if (counts.assets != assets.size) {
            return Result.failure(
                IllegalArgumentException("Manifest asset count ${counts.assets} != ${assets.size}")
            )
        }
        if (assets.any { !Checksums.isSha256Hex(it.sha256) || it.byteSize < 0 }) {
            return Result.failure(IllegalArgumentException("Invalid asset checksum/size"))
        }
        if (assets.groupBy { it.hash }.any { (_, group) -> group.size > 1 }) {
            return Result.failure(IllegalArgumentException("Duplicate asset hash"))
        }
        return Result.success(Unit)
    }

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        const val FORMAT_VERSION = 1

        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }

        fun decode(value: String): BackupManifest =
            json.decodeFromString(serializer(), value)
    }
}
