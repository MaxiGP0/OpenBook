package io.github.maxigp0.openbook.data.db

import io.github.maxigp0.openbook.domain.model.DraftStroke
import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.port.ClockPort

data class RecoveryInfo(
    val unclean: Boolean,
    val sessionId: String?,
    val drafts: List<DraftStroke>,
    val confirmedElements: Int,
    val pages: Int,
    val notebooks: Int
)

/**
 * Crash recovery policy. Confirmed elements are already durable via SQLite WAL;
 * drafts are promoted in (page, layer, sequence) order with a new position, or
 * discarded explicitly. Nothing is rewritten silently.
 */
class RecoveryService(
    private val database: OpenBookDatabase,
    private val clock: ClockPort = SystemClockPort
) {
    private suspend fun meta(): MetaDao = MetaDao(database.writableDatabase)
    private suspend fun drafts(): DraftStrokeDao = DraftStrokeDao(database.writableDatabase)

    suspend fun inspect(): RecoveryInfo {
        val db = database.writableDatabase
        val clean = MetaDao(db).get("clean_exit")
        return RecoveryInfo(
            unclean = clean == "0",
            sessionId = MetaDao(db).get("session_id"),
            drafts = DraftStrokeDao(db).all(),
            confirmedElements = ElementDao(db).count(),
            pages = PageDao(db).count(),
            notebooks = NotebookDao(db).count()
        )
    }

    suspend fun promoteDrafts(): Result<Int> = try {
        val runner = TransactionRunner(database, clock)
        val promoted = runner.transaction {
            val all = drafts().all().sortedWith(
                compareBy({ it.pageId.value }, { it.layerId.value }, { it.sequence })
            )
            var count = 0
            for (draft in all) {
                if (draft.points.size < 2) continue
                val next = nextPosition(draft.pageId.value, draft.layerId.value)
                val element = StrokeElement(
                    id = ElementId(draft.id),
                    pageId = draft.pageId,
                    layerId = draft.layerId,
                    position = next,
                    style = draft.style,
                    transform = draft.transform,
                    points = draft.points,
                    createdAt = clock.now(),
                    updatedAt = clock.now()
                )
                insertElement(element)
                deleteDraft(draft.id)
                count++
            }
            count
        }
        Result.success(promoted)
    } catch (t: Throwable) {
        Result.failure(t)
    }

    suspend fun discardDrafts(): Result<Int> = try {
        val runner = TransactionRunner(database, clock)
        val removed = runner.transaction {
            val all = drafts().all()
            all.forEach { deleteDraft(it.id) }
            all.size
        }
        Result.success(removed)
    } catch (t: Throwable) {
        Result.failure(t)
    }

    suspend fun markCleanExit() {
        meta().put("clean_exit", "1")
    }

    private fun nextPosition(pageId: String, layerId: String): Int {
        return database.writableDatabase.rawQuery(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM elements " +
                "WHERE page_id = ? AND layer_id = ? AND deleted_at IS NULL",
            arrayOf(pageId, layerId)
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }
}
