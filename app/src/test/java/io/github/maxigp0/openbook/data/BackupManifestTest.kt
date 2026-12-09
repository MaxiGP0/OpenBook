package io.github.maxigp0.openbook.data

import io.github.maxigp0.openbook.data.backup.BackupArchive
import io.github.maxigp0.openbook.data.backup.BackupAsset
import io.github.maxigp0.openbook.data.backup.BackupCounts
import io.github.maxigp0.openbook.data.backup.BackupManifest
import io.github.maxigp0.openbook.data.backup.Checksums
import io.github.maxigp0.openbook.data.backup.RestoreVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupManifestTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun serializesDecodesAndValidatesCounts() {
        val asset = BackupAsset(
            hash = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            mime = "image/png",
            byteSize = 3,
            sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        )
        val manifest = BackupManifest(
            schemaVersion = 1,
            appBuild = "0.1.0-test",
            createdAt = 1_700_000_000_000,
            notebooks = emptyList(),
            assets = listOf(asset),
            counts = BackupCounts(assets = 1)
        )

        val decoded = BackupManifest.decode(manifest.encode())
        assertEquals(manifest, decoded)
        assertTrue(decoded.validate(currentSchemaVersion = 1).isSuccess)
    }

    @Test
    fun rejectsNewerFormatOrSchema() {
        val base = BackupManifest(
            schemaVersion = 1,
            appBuild = "test",
            createdAt = 1,
            counts = BackupCounts()
        )
        assertFalse(base.copy(formatVersion = 2).validate(1).isSuccess)
        assertFalse(base.copy(schemaVersion = 2).validate(1).isSuccess)
        assertTrue(base.validate(1).isSuccess)
        assertTrue(base.copy(schemaVersion = 2).validate(2).isSuccess)
    }

    @Test
    fun rejectsAssetCountMismatch() {
        val base = BackupManifest(
            schemaVersion = 1,
            appBuild = "test",
            createdAt = 1,
            counts = BackupCounts(assets = 1)
        )
        assertFalse(base.validate(1).isSuccess)
    }

    @Test
    fun checksumsMatchKnownVectors() {
        assertEquals(3421780262L, Checksums.crc32("123456789".toByteArray()))
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Checksums.sha256("abc".toByteArray())
        )
        assertTrue(Checksums.isSha256Hex("a".repeat(64)))
        assertFalse(Checksums.isSha256Hex("a".repeat(63)))
    }

    @Test
    fun readsBundledManifestFixture() {
        val stream = javaClass.classLoader!!.getResourceAsStream("fixtures/backup_manifest.json")
        requireNotNull(stream) { "fixture missing" }
        val manifest = stream.use { BackupManifest.decode(it.readBytes().toString(Charsets.UTF_8)) }
        assertEquals(1, manifest.formatVersion)
        assertEquals(1, manifest.schemaVersion)
        assertTrue(manifest.validate(1).isSuccess)
    }

    @Test
    fun archiveRoundTripAndDryRun() {
        val bytes = "hello".toByteArray()
        val hash = Checksums.sha256(bytes)
        val dbFile = temp.newFile("library.db").apply { writeBytes(bytes) }
        val assetFile = temp.newFile(hash).apply { writeBytes(bytes) }
        val manifest = BackupManifest(
            schemaVersion = 1,
            appBuild = "test",
            createdAt = 1,
            notebooks = emptyList(),
            assets = listOf(BackupAsset(hash, "text/plain", bytes.size.toLong(), hash)),
            counts = BackupCounts(assets = 1)
        )
        val archive = temp.newFile("backup.openbook")
        BackupArchive.write(archive, manifest, dbFile, listOf(assetFile))

        val verification = RestoreVerifier.verify(archive, currentSchemaVersion = 1)
        assertTrue(verification.issues.toString(), verification.ok)
        assertEquals(hash, verification.manifest?.assets?.first()?.hash)

        val staging = temp.newFolder("staging")
        BackupArchive.extractTo(archive, staging)
        assertEquals(bytes.toList(), File(staging, "library.db").readBytes().toList())
        assertEquals(bytes.toList(), File(staging, "assets/${hash.take(2)}/$hash").readBytes().toList())
    }

    @Test
    fun dryRunRejectsZipSlipAndMissingManifest() {
        val zip = temp.newFile("hostile.openbook")
        ZipOutputStream(zip.outputStream()).use { output ->
            output.putNextEntry(ZipEntry("../evil.txt"))
            output.write("x".toByteArray())
            output.closeEntry()
        }
        val verification = RestoreVerifier.verify(zip, currentSchemaVersion = 1)
        assertFalse(verification.ok)
        assertTrue(verification.issues.any { it.code == "entry_not_allowed" })
        assertTrue(verification.issues.any { it.code == "missing_manifest" })
        assertFalse(BackupArchive.isAllowedEntry("../evil.txt"))
    }
}
