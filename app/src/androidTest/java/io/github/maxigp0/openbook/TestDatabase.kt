package io.github.maxigp0.openbook

import android.content.Context
import io.github.maxigp0.openbook.data.db.OpenBookDatabase
import java.util.UUID

class TestDatabase(context: Context) {
    private val appContext = context.applicationContext
    val name = "openbook-test-${UUID.randomUUID()}.db"
    val helper = OpenBookDatabase(appContext, name)

    fun cleanup() {
        helper.close()
        appContext.deleteDatabase(name)
    }
}
