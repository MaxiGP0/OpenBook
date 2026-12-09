package io.github.maxigp0.openbook.data.db

import android.database.sqlite.SQLiteDatabase

/**
 * Ordered migrations from the v1 baseline. The app stores both PRAGMA
 * user_version and meta['schema_version']; a newer schema is rejected in any
 * mode instead of being opened read-write.
 */
object Migrations {
    val MIGRATIONS: Map<Int, List<String>> = mapOf(
        1 to listOf(
            "ALTER TABLE notebooks ADD COLUMN archived_at INTEGER"
        )
    )

    fun migrate(db: SQLiteDatabase, fromVersion: Int, toVersion: Int) {
        require(fromVersion <= toVersion) { "cannot migrate backwards" }
        for (version in fromVersion until toVersion) {
            val statements = MIGRATIONS[version] ?: continue
            statements.forEach { db.execSQL(it) }
        }
    }

    fun migrateAndSetVersion(db: SQLiteDatabase, fromVersion: Int, toVersion: Int) {
        db.beginTransaction()
        try {
            migrate(db, fromVersion, toVersion)
            db.execSQL("PRAGMA user_version = $toVersion")
            db.execSQL(
                "INSERT OR REPLACE INTO meta(key, value) VALUES('schema_version', '$toVersion')"
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
