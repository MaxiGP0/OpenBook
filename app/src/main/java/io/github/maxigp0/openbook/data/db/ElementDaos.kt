package io.github.maxigp0.openbook.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import io.github.maxigp0.openbook.domain.model.DraftStroke
import io.github.maxigp0.openbook.domain.model.Element
import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.PageId

class ElementDao(private val db: SQLiteDatabase) {
    suspend fun upsert(element: Element) {
        val values = EntityMappers.elementToValues(element)
        values.putNull("deleted_at")
        val updated = db.update("elements", values, "id = ?", arrayOf(element.id.value))
        if (updated == 0) db.insertOrThrow("elements", null, values)
    }

    suspend fun delete(id: ElementId, now: Long) {
        val values = ContentValues().apply { put("deleted_at", now) }
        db.update("elements", values, "id = ?", arrayOf(id.value))
    }

    suspend fun byId(id: ElementId, includeDeleted: Boolean = true): Element? {
        val where = if (includeDeleted) "id = ?" else "id = ? AND deleted_at IS NULL"
        return db.query("elements", null, where, arrayOf(id.value), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) EntityMappers.elementFromCursor(cursor) else null
        }
    }

    suspend fun byPage(pageId: PageId): List<Element> =
        db.query(
            "elements",
            null,
            "page_id = ? AND deleted_at IS NULL",
            arrayOf(pageId.value),
            null,
            null,
            "layer_id ASC, position ASC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(EntityMappers.elementFromCursor(cursor))
            }
        }

    suspend fun byLayer(pageId: PageId, layerId: LayerId): List<Element> =
        db.query(
            "elements",
            null,
            "page_id = ? AND layer_id = ? AND deleted_at IS NULL",
            arrayOf(pageId.value, layerId.value),
            null,
            null,
            "position ASC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(EntityMappers.elementFromCursor(cursor))
            }
        }

    suspend fun count(pageId: PageId? = null): Int {
        val where = buildString {
            append("deleted_at IS NULL")
            if (pageId != null) append(" AND page_id = ?")
        }
        val args = if (pageId == null) null else arrayOf(pageId.value)
        return db.rawQuery("SELECT COUNT(*) FROM elements WHERE $where", args).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }
}

class DraftStrokeDao(private val db: SQLiteDatabase) {
    suspend fun upsert(draft: DraftStroke) {
        val values = EntityMappers.draftToValues(draft)
        val updated = db.update("draft_strokes", values, "id = ?", arrayOf(draft.id))
        if (updated == 0) db.insertOrThrow("draft_strokes", null, values)
    }

    suspend fun delete(id: String) {
        db.delete("draft_strokes", "id = ?", arrayOf(id))
    }

    suspend fun byId(id: String): DraftStroke? =
        db.query("draft_strokes", null, "id = ?", arrayOf(id), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) EntityMappers.draftFromCursor(cursor) else null
        }

    suspend fun byPage(pageId: PageId): List<DraftStroke> =
        db.query(
            "draft_strokes",
            null,
            "page_id = ?",
            arrayOf(pageId.value),
            null,
            null,
            "layer_id ASC, sequence ASC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(EntityMappers.draftFromCursor(cursor))
            }
        }

    suspend fun all(): List<DraftStroke> =
        db.query("draft_strokes", null, null, null, null, null, "page_id ASC, sequence ASC")
            .use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(EntityMappers.draftFromCursor(cursor))
                }
            }

    suspend fun count(): Int =
        db.rawQuery("SELECT COUNT(*) FROM draft_strokes", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
}
