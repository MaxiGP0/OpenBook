package io.github.maxigp0.openbook.diag

import android.content.Context
import android.os.Build
import io.github.maxigp0.openbook.BuildConfig
import io.github.maxigp0.openbook.data.db.AssetDao
import io.github.maxigp0.openbook.data.db.ElementDao
import io.github.maxigp0.openbook.data.db.FolderDao
import io.github.maxigp0.openbook.data.db.MetaDao
import io.github.maxigp0.openbook.data.db.NotebookDao
import io.github.maxigp0.openbook.data.db.OpenBookDatabase
import io.github.maxigp0.openbook.data.db.PageDao
import io.github.maxigp0.openbook.data.db.RecoveryService
import io.github.maxigp0.openbook.data.settings.CalibrationRepository
import io.github.maxigp0.openbook.util.AppJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Local support ZIP with manifest, counters, calibration summary, logs and
 * schema state. It intentionally excludes ink coordinates and PDF text.
 */
class SupportBundle(
    private val context: Context,
    private val database: OpenBookDatabase,
    private val counters: Counters,
    private val log: DiagnosticsLog,
    private val calibration: CalibrationRepository
) {
    suspend fun create(): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val outputDir = File(context.filesDir, "diagnostics").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val file = File(outputDir, "support-$stamp.zip")
            val db = database.writableDatabase
            val recovery = RecoveryService(database).inspect()
            val activeCalibration = calibration.active()
            val manifest = SupportManifest(
                app = "OpenBook",
                build = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                device = "${Build.MANUFACTURER} ${Build.MODEL}",
                android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                schemaVersion = database.userVersion(),
                generatedAt = System.currentTimeMillis(),
                folders = FolderDao(db).count(),
                notebooks = NotebookDao(db).count(),
                pages = PageDao(db).count(),
                elements = ElementDao(db).count(),
                assets = AssetDao(db).count(),
                uncleanExit = recovery.unclean,
                acceptThreshold = activeCalibration?.acceptThreshold,
                rejectThreshold = activeCalibration?.rejectThreshold
            )
            ZipOutputStream(file.outputStream().buffered()).use { zip ->
                zip.putText("manifest.json", AppJson.instance.encodeToString(SupportManifest.serializer(), manifest))
                zip.putText(
                    "counters.json",
                    AppJson.instance.encodeToString(
                        MapSerializer(String.serializer(), Long.serializer()),
                        counters.snapshot()
                    )
                )
                zip.putText(
                    "calibration.txt",
                    if (activeCalibration == null) {
                        "Sin calibración guardada\n"
                    } else {
                        "session=${activeCalibration.sessionId}\n" +
                            "samples=${activeCalibration.sampleCount}\n" +
                            "accept=${activeCalibration.acceptThreshold}\n" +
                            "reject=${activeCalibration.rejectThreshold}\n" +
                            "gap=${activeCalibration.gap}\n" +
                            "glove=${activeCalibration.gloveMode}\n" +
                            "device=${activeCalibration.deviceModel}\n"
                    }
                )
                zip.putText("logs.txt", log.snapshot())
                zip.putText(
                    "crash.txt",
                    "clean_exit=${MetaDao(db).get("clean_exit")}\n" +
                        "session_id=${MetaDao(db).get("session_id")}\n" +
                        "drafts=${recovery.drafts.size}\n" +
                        "confirmed_elements=${recovery.confirmedElements}\n"
                )
                zip.putText("lost_stroke.txt", LOST_STROKE_DEFINITION + "\n")
                zip.putText("schema.txt", "version=${database.userVersion()}\njournal=${database.journalMode()}\n")
            }
            require(file.isFile && file.length() > 0) { "support bundle empty" }
            file
        }
    }
}

private fun ZipOutputStream.putText(name: String, text: String) {
    putNextEntry(ZipEntry(name))
    write(text.toByteArray(Charsets.UTF_8))
    closeEntry()
}
