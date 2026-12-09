package io.github.maxigp0.openbook.data.backup

import java.io.File
import java.util.zip.ZipFile

data class RestoreIssue(val code: String, val message: String)

data class RestoreVerification(
    val ok: Boolean,
    val manifest: BackupManifest?,
    val entries: List<String>,
    val issues: List<RestoreIssue>
)

/**
 * Dry-run verification before any file is moved: allowlist, canonical paths,
 * entry/size caps, manifest version, counts and per-asset SHA-256.
 */
object RestoreVerifier {
    private const val MAX_ENTRIES = 10_000
    private const val MAX_TOTAL_UNCOMPRESSED = 2L * 1024 * 1024 * 1024
    private const val MAX_ASSET_BYTES = 500L * 1024 * 1024

    fun verify(zip: File, currentSchemaVersion: Int): RestoreVerification {
        val issues = ArrayList<RestoreIssue>()
        val entries = ArrayList<String>()
        var totalUncompressed = 0L
        var manifest: BackupManifest? = null
        if (!zip.isFile) {
            return RestoreVerification(
                ok = false,
                manifest = null,
                entries = emptyList(),
                issues = listOf(RestoreIssue("missing_zip", "Backup file does not exist"))
            )
        }

        try {
            ZipFile(zip).use { archive ->
                val zipEntries = archive.entries().asSequence().toList()
                if (zipEntries.size > MAX_ENTRIES) {
                    issues.add(RestoreIssue("too_many_entries", "> $MAX_ENTRIES entries"))
                }
                for (entry in zipEntries) {
                    entries.add(entry.name)
                    if (entry.isDirectory) continue
                    if (!BackupArchive.isAllowedEntry(entry.name)) {
                        issues.add(RestoreIssue("entry_not_allowed", entry.name))
                        continue
                    }
                    if (entry.size > MAX_ASSET_BYTES) {
                        issues.add(RestoreIssue("entry_too_large", "${entry.name}: ${entry.size}"))
                    }
                    totalUncompressed += entry.size.coerceAtLeast(0)
                    if (totalUncompressed > MAX_TOTAL_UNCOMPRESSED) {
                        issues.add(RestoreIssue("zip_too_large", "uncompressed > 2 GB"))
                    }
                }

                val manifestEntry = archive.getEntry(BackupArchive.MANIFEST_ENTRY)
                if (manifestEntry == null) {
                    issues.add(RestoreIssue("missing_manifest", "manifest.json missing"))
                } else {
                    manifest = runCatching {
                        archive.getInputStream(manifestEntry).use {
                            BackupManifest.decode(it.readBytes().toString(Charsets.UTF_8))
                        }
                    }.getOrElse {
                        issues.add(RestoreIssue("invalid_manifest", it.message ?: "cannot parse manifest"))
                        null
                    }
                }

                if (archive.getEntry(BackupArchive.DATABASE_ENTRY) == null) {
                    issues.add(RestoreIssue("missing_database", "library.db missing"))
                }

                val parsed = manifest
                if (parsed != null) {
                    parsed.validate(currentSchemaVersion).onFailure {
                        issues.add(RestoreIssue("unsupported_manifest", it.message ?: "invalid manifest"))
                    }
                    if (parsed.counts.assets != parsed.assets.size) {
                        issues.add(RestoreIssue("asset_count_mismatch", "counts.assets mismatch"))
                    }
                    for (asset in parsed.assets) {
                        val entryName = "assets/${asset.hash.take(2)}/${asset.hash}"
                        val entry = archive.getEntry(entryName)
                        if (entry == null) {
                            issues.add(RestoreIssue("missing_asset", asset.hash))
                            continue
                        }
                        if (entry.size != asset.byteSize) {
                            issues.add(
                                RestoreIssue(
                                    "asset_size_mismatch",
                                    "${asset.hash}: ${entry.size} != ${asset.byteSize}"
                                )
                            )
                        }
                        val actual = archive.getInputStream(entry).use { Checksums.sha256(it) }
                        if (actual != asset.sha256) {
                            issues.add(RestoreIssue("asset_checksum_mismatch", asset.hash))
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            issues.add(RestoreIssue("zip_error", t.message ?: "cannot read zip"))
        }

        return RestoreVerification(
            ok = issues.isEmpty(),
            manifest = manifest,
            entries = entries,
            issues = issues
        )
    }
}
