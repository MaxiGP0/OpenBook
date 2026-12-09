package io.github.maxigp0.openbook.diag

import io.github.maxigp0.openbook.data.db.MetaDao
import io.github.maxigp0.openbook.domain.port.ClockPort
import java.util.UUID

data class RecoveryState(
    val unclean: Boolean,
    val sessionId: String,
    val previousSessionId: String?
)

/**
 * Minimal crash marker: clean_exit is set to 0 when the app starts and to 1 only
 * when there are no pending writes. onDestroy is never used as a guarantee.
 */
class CrashMarker(
    private val meta: MetaDao,
    private val clock: ClockPort,
    private val newSessionId: () -> String = { UUID.randomUUID().toString() }
) {
    suspend fun markStart(): RecoveryState {
        val previousClean = meta.get(KEY_CLEAN_EXIT)
        val previousSession = meta.get(KEY_SESSION_ID)
        val session = newSessionId()
        meta.put(KEY_CLEAN_EXIT, "0")
        meta.put(KEY_SESSION_ID, session)
        meta.put(KEY_STARTED_AT, clock.now().toString())
        return RecoveryState(
            unclean = previousClean == "0",
            sessionId = session,
            previousSessionId = previousSession
        )
    }

    suspend fun markCleanExit() {
        meta.put(KEY_CLEAN_EXIT, "1")
    }

    suspend fun wasUnclean(): Boolean = meta.get(KEY_CLEAN_EXIT) == "0"

    private companion object {
        const val KEY_CLEAN_EXIT = "clean_exit"
        const val KEY_SESSION_ID = "session_id"
        const val KEY_STARTED_AT = "session_started_at"
    }
}
