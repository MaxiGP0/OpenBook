package io.github.maxigp0.openbook

import android.content.Context
import io.github.maxigp0.openbook.app.service.BackupService
import io.github.maxigp0.openbook.app.service.ExportService
import io.github.maxigp0.openbook.app.service.PdfImportService
import io.github.maxigp0.openbook.data.asset.AssetStore
import io.github.maxigp0.openbook.data.backup.BackupManager
import io.github.maxigp0.openbook.data.db.AssetDao
import io.github.maxigp0.openbook.data.db.MetaDao
import io.github.maxigp0.openbook.data.db.OpenBookDatabase
import io.github.maxigp0.openbook.data.db.RecoveryInfo
import io.github.maxigp0.openbook.data.db.RecoveryService
import io.github.maxigp0.openbook.data.db.SettingsDao
import io.github.maxigp0.openbook.data.db.SqliteNotebookPort
import io.github.maxigp0.openbook.data.db.SystemClockPort
import io.github.maxigp0.openbook.data.db.TransactionCommandExecutor
import io.github.maxigp0.openbook.data.db.TransactionRunner
import io.github.maxigp0.openbook.data.db.WriteBarrier
import io.github.maxigp0.openbook.data.settings.CalibrationRepository
import io.github.maxigp0.openbook.data.settings.SettingsRepository
import io.github.maxigp0.openbook.diag.CrashMarker
import io.github.maxigp0.openbook.diag.Counters
import io.github.maxigp0.openbook.diag.DiagnosticsLog
import io.github.maxigp0.openbook.diag.SupportBundle
import io.github.maxigp0.openbook.domain.command.SaveState
import io.github.maxigp0.openbook.domain.service.CalibrationService
import io.github.maxigp0.openbook.domain.service.NotebookService
import io.github.maxigp0.openbook.util.AppDispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Manual dependency container. It owns the single writer, the asset store and
 * the recovery marker; ViewModels receive it instead of building dependencies.
 */
class AppContainer(
    val context: Context,
    databaseName: String = OpenBookDatabase.DEFAULT_NAME,
    assetsRoot: File = File(context.applicationContext.filesDir, "assets"),
    backupsDir: File = File(context.applicationContext.filesDir, "backups"),
    val dispatchers: AppDispatchers = AppDispatchers()
) {
    val scope = CoroutineScope(SupervisorJob() + dispatchers.default)

    val database = OpenBookDatabase(context.applicationContext, databaseName)
    val writeBarrier = WriteBarrier()
    val transactionRunner = TransactionRunner(database)
    val commandExecutor = TransactionCommandExecutor(transactionRunner, writeBarrier)
    val assetStore = AssetStore(
        root = assetsRoot,
        referencedHashes = {
            AssetDao(database.writableDatabase).all().map { it.hash }.toSet()
        }
    )
    val backupManager = BackupManager(
        database = database,
        assetStore = assetStore,
        outputDir = backupsDir,
        appBuild = BuildConfig.VERSION_NAME,
        barrier = writeBarrier
    )
    val notebookPort = SqliteNotebookPort(database)
    val notebookService = NotebookService(notebookPort, commandExecutor, SystemClockPort)
    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(SettingsDao(database.writableDatabase), context)
    }
    val calibrationRepository = CalibrationRepository(database)
    val calibrationService = CalibrationService(calibrationRepository, SystemClockPort)
    val recoveryService = RecoveryService(database)
    val crashMarker: CrashMarker by lazy {
        CrashMarker(MetaDao(database.writableDatabase), SystemClockPort)
    }
    val diagnosticsLog = DiagnosticsLog(context.applicationContext)
    val counters = Counters()
    val supportBundle = SupportBundle(
        context = context.applicationContext,
        database = database,
        counters = counters,
        log = diagnosticsLog,
        calibration = calibrationRepository
    )
    val exportService = ExportService(context.applicationContext, database)
    val backupService = BackupService(context.applicationContext, backupManager)
    val pdfImportService = PdfImportService(assetStore)

    private val mutableRecoveryInfo = MutableStateFlow<RecoveryInfo?>(null)
    val recoveryInfo: StateFlow<RecoveryInfo?> = mutableRecoveryInfo.asStateFlow()
    private val mutableStartupReady = MutableStateFlow(false)
    val startupReady: StateFlow<Boolean> = mutableStartupReady.asStateFlow()

    fun start() {
        scope.launch(dispatchers.io) {
            val state = crashMarker.markStart()
            diagnosticsLog.append("app", "start session=${state.sessionId} unclean=${state.unclean}")
            val info = recoveryService.inspect().copy(unclean = state.unclean)
            mutableRecoveryInfo.value = info
            mutableStartupReady.value = true
        }
    }

    fun refreshRecoveryInfo() {
        scope.launch(dispatchers.io) {
            mutableRecoveryInfo.value = recoveryService.inspect()
        }
    }

    fun markCleanExitIfSaved() {
        if (commandExecutor.state.value == SaveState.Saved) {
            scope.launch(dispatchers.io) { crashMarker.markCleanExit() }
        }
    }

    fun close() {
        database.close()
    }
}
