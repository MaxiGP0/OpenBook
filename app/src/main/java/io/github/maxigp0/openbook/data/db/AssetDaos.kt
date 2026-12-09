package io.github.maxigp0.openbook.data.db

import android.database.sqlite.SQLiteDatabase
import io.github.maxigp0.openbook.domain.model.AssetHash
import io.github.maxigp0.openbook.domain.model.CalibrationRecord
import io.github.maxigp0.openbook.domain.model.CalibrationSample

class AssetDao(private val db: SQLiteDatabase) {
    suspend fun insert(asset: AssetRecord) {
        db.insertWithOnConflict(
            "assets",
            null,
            EntityMappers.assetToValues(asset),
            SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    suspend fun byHash(hash: AssetHash): AssetRecord? =
        db.query("assets", null, "hash = ?", arrayOf(hash.value), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) EntityMappers.assetFromCursor(cursor) else null
        }

    suspend fun all(): List<AssetRecord> =
        db.query("assets", null, null, null, null, null, "hash ASC").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(EntityMappers.assetFromCursor(cursor))
            }
        }

    suspend fun addRef(hash: AssetHash, ownerType: String, ownerId: String) {
        db.execSQL(
            "INSERT OR IGNORE INTO asset_refs(asset_hash, owner_type, owner_id) VALUES(?, ?, ?)",
            arrayOf(hash.value, ownerType, ownerId)
        )
    }

    suspend fun clearRefs(ownerType: String, ownerId: String) {
        db.delete(
            "asset_refs",
            "owner_type = ? AND owner_id = ?",
            arrayOf(ownerType, ownerId)
        )
    }

    suspend fun refs(): List<Triple<AssetHash, String, String>> =
        db.query("asset_refs", null, null, null, null, null, "asset_hash ASC").use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Triple(
                            AssetHash(cursor.getString(cursor.getColumnIndexOrThrow("asset_hash"))),
                            cursor.getString(cursor.getColumnIndexOrThrow("owner_type")),
                            cursor.getString(cursor.getColumnIndexOrThrow("owner_id"))
                        )
                    )
                }
            }
        }

    suspend fun referencedHashes(): Set<AssetHash> =
        db.rawQuery("SELECT DISTINCT asset_hash FROM asset_refs", null).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(AssetHash(cursor.getString(0)))
            }
        }

    suspend fun deleteUnreferenced(): Int =
        db.delete(
            "assets",
            "hash NOT IN (SELECT asset_hash FROM asset_refs)",
            null
        )

    suspend fun count(): Int =
        db.rawQuery("SELECT COUNT(*) FROM assets", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
}

class CalibrationDao(private val db: SQLiteDatabase) {
    suspend fun save(record: CalibrationRecord, samples: List<CalibrationSample>) {
        db.insertOrThrow("calibration", null, EntityMappers.calibrationToValues(record))
        samples.forEach {
            db.insertOrThrow("calibration_samples", null, EntityMappers.calibrationSampleToValues(it))
        }
    }

    suspend fun active(): CalibrationRecord? =
        db.query("calibration", null, null, null, null, null, "id DESC", "1").use { cursor ->
            if (cursor.moveToFirst()) EntityMappers.calibrationFromCursor(cursor) else null
        }

    suspend fun samples(sessionId: String): List<CalibrationSample> =
        db.query(
            "calibration_samples",
            null,
            "session_id = ?",
            arrayOf(sessionId),
            null,
            null,
            "id ASC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(EntityMappers.calibrationSampleFromCursor(cursor))
            }
        }

    suspend fun clear() {
        db.delete("calibration_samples", null, null)
        db.delete("calibration", null, null)
    }

    suspend fun count(): Int =
        db.rawQuery("SELECT COUNT(*) FROM calibration", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
}
