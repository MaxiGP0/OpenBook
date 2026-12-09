package io.github.maxigp0.openbook.data.settings

import io.github.maxigp0.openbook.data.db.CalibrationDao
import io.github.maxigp0.openbook.data.db.OpenBookDatabase
import io.github.maxigp0.openbook.domain.model.CalibrationRecord
import io.github.maxigp0.openbook.domain.model.CalibrationSample
import io.github.maxigp0.openbook.domain.port.CalibrationPort

class CalibrationRepository(
    private val database: OpenBookDatabase
) : CalibrationPort {
    private fun dao() = CalibrationDao(database.writableDatabase)

    override suspend fun save(record: CalibrationRecord, samples: List<CalibrationSample>) {
        dao().save(record, samples)
    }

    override suspend fun active(): CalibrationRecord? = dao().active()

    override suspend fun clear() {
        dao().clear()
    }

    suspend fun samples(sessionId: String): List<CalibrationSample> = dao().samples(sessionId)
}
