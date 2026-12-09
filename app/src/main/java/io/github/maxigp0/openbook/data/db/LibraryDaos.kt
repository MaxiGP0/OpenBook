package io.github.maxigp0.openbook.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import io.github.maxigp0.openbook.domain.model.Folder
import io.github.maxigp0.openbook.domain.model.FolderId
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.domain.model.NotebookId

class FolderDao(private val db: SQLiteDatabase) {
    suspend fun insert(folder: Folder) {
        val values = EntityMappers.folderToValues(folder)
        val updated = db.update("folders", values, "id = ?", arrayOf(folder.id.value))
        if (updated == 0) db.insertOrThrow("folders", null, values)
    }

    suspend fun update(folder: Folder) = insert(folder)

    suspend fun delete(id: FolderId) {
        db.delete("folders", "id = ?", arrayOf(id.value))
    }

    suspend fun all(): List<Folder> =
        db.query("folders", null, null, null, null, null, "position ASC").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(EntityMappers.folderFromCursor(cursor))
            }
        }

    suspend fun byId(id: FolderId): Folder? =
        db.query("folders", null, "id = ?", arrayOf(id.value), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) EntityMappers.folderFromCursor(cursor) else null
        }

    suspend fun count(): Int =
        db.rawQuery("SELECT COUNT(*) FROM folders", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
}

class NotebookDao(private val db: SQLiteDatabase) {
    suspend fun upsert(notebook: Notebook, restore: Boolean = true) {
        val values = EntityMappers.notebookToValues(notebook)
        if (restore) values.putNull("deleted_at")
        val updated = db.update("notebooks", values, "id = ?", arrayOf(notebook.id.value))
        if (updated == 0) db.insertOrThrow("notebooks", null, values)
    }

    suspend fun delete(id: NotebookId, now: Long) {
        val values = ContentValues().apply { put("deleted_at", now) }
        db.update("notebooks", values, "id = ?", arrayOf(id.value))
    }

    suspend fun all(folderId: FolderId?): List<Notebook> {
        val where = if (folderId == null) {
            "deleted_at IS NULL AND folder_id IS NULL"
        } else {
            "deleted_at IS NULL AND folder_id = ?"
        }
        val args = if (folderId == null) null else arrayOf(folderId.value)
        return db.query("notebooks", null, where, args, null, null, "position ASC").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(EntityMappers.notebookFromCursor(cursor))
            }
        }
    }

    suspend fun byId(id: NotebookId, includeDeleted: Boolean = true): Notebook? {
        val where = if (includeDeleted) "id = ?" else "id = ? AND deleted_at IS NULL"
        return db.query("notebooks", null, where, arrayOf(id.value), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) EntityMappers.notebookFromCursor(cursor) else null
        }
    }

    suspend fun allLive(): List<Notebook> =
        db.query("notebooks", null, "deleted_at IS NULL", null, null, null, "position ASC")
            .use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(EntityMappers.notebookFromCursor(cursor))
                }
            }

    suspend fun setOrder(folderId: FolderId?, order: List<NotebookId>) {
        order.forEachIndexed { index, notebookId ->
            val values = ContentValues().apply { put("position", index) }
            val where = if (folderId == null) {
                "id = ? AND folder_id IS NULL"
            } else {
                "id = ? AND folder_id = ?"
            }
            val args = if (folderId == null) {
                arrayOf(notebookId.value)
            } else {
                arrayOf(notebookId.value, folderId.value)
            }
            db.update("notebooks", values, where, args)
        }
    }

    suspend fun count(): Int =
        db.rawQuery("SELECT COUNT(*) FROM notebooks WHERE deleted_at IS NULL", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
}

class SettingsDao(private val db: SQLiteDatabase) {
    suspend fun get(key: String): String? =
        db.query("settings", arrayOf("value"), "key = ?", arrayOf(key), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    suspend fun put(key: String, value: String) {
        val values = ContentValues().apply {
            put("key", key)
            put("value", value)
        }
        db.insertWithOnConflict("settings", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun all(): Map<String, String> =
        db.query("settings", null, null, null, null, null, "key ASC").use { cursor ->
            buildMap {
                while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1))
            }
        }
}

class MetaDao(private val db: SQLiteDatabase) {
    suspend fun get(key: String): String? =
        db.query("meta", arrayOf("value"), "key = ?", arrayOf(key), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    suspend fun put(key: String, value: String) {
        val values = ContentValues().apply {
            put("key", key)
            put("value", value)
        }
        db.insertWithOnConflict("meta", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }
}
