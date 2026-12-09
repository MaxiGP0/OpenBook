package io.github.maxigp0.openbook.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.maxigp0.openbook.data.db.DraftStrokeDao
import io.github.maxigp0.openbook.data.db.ElementDao
import io.github.maxigp0.openbook.data.db.MetaDao
import io.github.maxigp0.openbook.data.db.OpenBookDatabase
import io.github.maxigp0.openbook.data.db.RecoveryService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KillVerifierTest {
    @Test
    fun confirmsProcessKillKeepsConfirmedAndPromotesDraft() {
        assumeTrue(enabled())
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = OpenBookDatabase(context, KillWriterTest.KILL_DB)
        try {
            runBlocking {
                assertEquals("0", MetaDao(helper.writableDatabase).get("clean_exit"))
                assertEquals(1, ElementDao(helper.writableDatabase).count())
                assertEquals(1, DraftStrokeDao(helper.writableDatabase).count())

                val service = RecoveryService(helper)
                val info = service.inspect()
                assertTrue(info.unclean)
                assertEquals(1, info.confirmedElements)
                assertEquals(1, info.drafts.size)

                assertEquals(1, service.promoteDrafts().getOrThrow())
                assertEquals(2, ElementDao(helper.writableDatabase).count())
                assertEquals(0, DraftStrokeDao(helper.writableDatabase).count())
                service.markCleanExit()
            }
        } finally {
            helper.close()
            context.deleteDatabase(KillWriterTest.KILL_DB)
        }
    }

    private fun enabled(): Boolean =
        InstrumentationRegistry.getArguments().getString(KillWriterTest.ARG) == "true"
}
