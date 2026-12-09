package io.github.maxigp0.openbook.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

/**
 * SQLiteOpenHelper for library.db. WAL, foreign keys and busy timeout are set
 * before every open; draft/element commands rely on one serialized writer.
 */
class OpenBookDatabase(
    context: Context,
    name: String = DEFAULT_NAME
) : SQLiteOpenHelper(context.applicationContext, name, null, Schema.VERSION) {

    private val appContext = context.applicationContext
    private val databaseName = name

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        db.rawQuery("PRAGMA busy_timeout = 5000", null).use { it.moveToFirst() }
        db.rawQuery("PRAGMA synchronous = NORMAL", null).use { it.moveToFirst() }
    }

    override fun onCreate(db: SQLiteDatabase) {
        Schema.CREATE_STATEMENTS.forEach { db.execSQL(it) }
        db.execSQL("PRAGMA user_version = ${Schema.VERSION}")
        db.execSQL(
            "INSERT OR REPLACE INTO meta(key, value) VALUES('schema_version', '${Schema.VERSION}')"
        )
        db.execSQL("INSERT OR REPLACE INTO meta(key, value) VALUES('clean_exit', '1')")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        Migrations.migrateAndSetVersion(db, oldVersion, newVersion)
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        throw SQLiteException(
            "Database schema v$oldVersion is newer than this app (v$newVersion); " +
                "open it with the newer app or restore a compatible backup"
        )
    }

    fun checkpointFull() {
        writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0)
        }
    }

    fun quickCheck(): Boolean {
        writableDatabase.rawQuery("PRAGMA quick_check", null).use { cursor ->
            return cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
        }
    }

    fun userVersion(): Int {
        writableDatabase.rawQuery("PRAGMA user_version", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else -1
        }
    }

    fun journalMode(): String {
        writableDatabase.rawQuery("PRAGMA journal_mode", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else ""
        }
    }

    fun databaseFile(): File = appContext.getDatabasePath(databaseName)

    companion object {
        const val DEFAULT_NAME = "library.db"
    }
}
