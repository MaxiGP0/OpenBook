package io.github.maxigp0.openbook.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import io.github.maxigp0.openbook.domain.model.Layer
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.model.Page
import io.github.maxigp0.openbook.domain.model.PageId

class PageDao(private val db: SQLiteDatabase) {
    suspend fun upsert(page: Page) {
        val values = EntityMappers.pageToValues(page)
        values.putNull("deleted_at")
        val updated = db.update("pages", values, "id = ?", arrayOf(page.id.value))
        if (updated == 0) db.insertOrThrow("pages", null, values)
    }

    suspend fun delete(id: PageId, now: Long) {
        val values = ContentValues().apply { put("deleted_at", now) }
        db.update("pages", values, "id = ?", arrayOf(id.value))
    }

    suspend fun all(notebookId: NotebookId): List<Page> =
        db.query(
            "pages",
            null,
            "notebook_id = ? AND deleted_at IS NULL",
            arrayOf(notebookId.value),
            null,
            null,
            "position ASC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(EntityMappers.pageFromCursor(cursor))
            }
        }

    suspend fun byId(id: PageId, includeDeleted: Boolean = true): Page? {
        val where = if (includeDeleted) "id = ?" else "id = ? AND deleted_at IS NULL"
        return db.query("pages", null, where, arrayOf(id.value), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) EntityMappers.pageFromCursor(cursor) else null
        }
    }

    suspend fun setOrder(notebookId: NotebookId, order: List<PageId>) {
        db.execSQL(
            "UPDATE pages SET position = -position - 1 " +
                "WHERE notebook_id = ? AND deleted_at IS NULL",
            arrayOf(notebookId.value)
        )
        order.forEachIndexed { index, pageId ->
            val values = ContentValues().apply { put("position", index) }
            db.update(
                "pages",
                values,
                "id = ? AND notebook_id = ? AND deleted_at IS NULL",
                arrayOf(pageId.value, notebookId.value)
            )
        }
    }

    suspend fun count(notebookId: NotebookId? = null): Int {
        val where = buildString {
            append("deleted_at IS NULL")
            if (notebookId != null) append(" AND notebook_id = ?")
        }
        val args = if (notebookId == null) null else arrayOf(notebookId.value)
        return db.rawQuery("SELECT COUNT(*) FROM pages WHERE $where", args).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }
}

class LayerDao(private val db: SQLiteDatabase) {
    suspend fun upsert(layer: Layer) {
        val values = EntityMappers.layerToValues(layer)
        values.putNull("deleted_at")
        val updated = db.update("layers", values, "id = ?", arrayOf(layer.id.value))
        if (updated == 0) db.insertOrThrow("layers", null, values)
    }

    suspend fun delete(id: LayerId, now: Long) {
        val values = ContentValues().apply { put("deleted_at", now) }
        db.update("layers", values, "id = ?", arrayOf(id.value))
    }

    suspend fun byPage(pageId: PageId): List<Layer> =
        db.query(
            "layers",
            null,
            "page_id = ? AND deleted_at IS NULL",
            arrayOf(pageId.value),
            null,
            null,
            "position ASC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(EntityMappers.layerFromCursor(cursor))
            }
        }

    suspend fun byId(id: LayerId, includeDeleted: Boolean = true): Layer? {
        val where = if (includeDeleted) "id = ?" else "id = ? AND deleted_at IS NULL"
        return db.query("layers", null, where, arrayOf(id.value), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) EntityMappers.layerFromCursor(cursor) else null
        }
    }

    suspend fun setOrder(pageId: PageId, order: List<LayerId>) {
        db.execSQL(
            "UPDATE layers SET position = -position - 1 " +
                "WHERE page_id = ? AND deleted_at IS NULL",
            arrayOf(pageId.value)
        )
        order.forEachIndexed { index, layerId ->
            val values = ContentValues().apply { put("position", index) }
            db.update(
                "layers",
                values,
                "id = ? AND page_id = ? AND deleted_at IS NULL",
                arrayOf(layerId.value, pageId.value)
            )
        }
    }

    suspend fun count(pageId: PageId? = null): Int {
        val where = buildString {
            append("deleted_at IS NULL")
            if (pageId != null) append(" AND page_id = ?")
        }
        val args = if (pageId == null) null else arrayOf(pageId.value)
        return db.rawQuery("SELECT COUNT(*) FROM layers WHERE $where", args).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }
}
