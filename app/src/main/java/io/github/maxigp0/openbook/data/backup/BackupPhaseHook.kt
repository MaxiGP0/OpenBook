package io.github.maxigp0.openbook.data.backup

enum class BackupPhase {
    BACKUP_TEMP,
    RESTORE_STAGING_VERIFIED,
    RESTORE_NEW_MOVED
}

/**
 * Test seam for 0B kill orchestration. Production uses NONE; the debug tests
 * kill the process exactly at one phase and a second process verifies rollback.
 */
fun interface BackupPhaseHook {
    fun onPhase(phase: BackupPhase)

    companion object {
        val NONE = BackupPhaseHook { }
    }
}
