package io.github.maxigp0.openbook.domain

import io.github.maxigp0.openbook.domain.command.Command
import io.github.maxigp0.openbook.domain.command.CommandStack
import io.github.maxigp0.openbook.domain.command.CompositeCommand
import io.github.maxigp0.openbook.domain.port.TransactionPort
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandStackTest {
    private class RecordingCommand(
        override val id: String,
        private val log: MutableList<String>,
        private val failExecute: Boolean = false
    ) : Command {
        override suspend fun execute(tx: TransactionPort): Result<Unit> {
            if (failExecute) return Result.failure(IllegalStateException("boom"))
            log.add("exec:$id")
            return Result.success(Unit)
        }

        override suspend fun undo(tx: TransactionPort): Result<Unit> {
            log.add("undo:$id")
            return Result.success(Unit)
        }
    }

    @Test
    fun fifoOrderAndFiftyCommandLimit() = runTest {
        val log = mutableListOf<String>()
        val stack = CommandStack(50)
        repeat(51) { index ->
            assertTrue(stack.execute(RecordingCommand("c$index", log), NoopTransactionPort).isSuccess)
        }

        assertEquals(50, stack.size)
        assertTrue(stack.canUndo)
        repeat(50) {
            assertTrue(stack.undo(NoopTransactionPort).isSuccess)
        }

        assertFalse(stack.canUndo)
        assertFalse(log.contains("undo:c0"))
        assertTrue(log.contains("undo:c1"))
        assertEquals("exec:c0", log.first())
        assertTrue(stack.canRedo)

        assertTrue(stack.redo(NoopTransactionPort).isSuccess)
        assertEquals("exec:c1", log.last())
        assertEquals(1, stack.size)
    }

    @Test
    fun failedExecuteIsNotPushed() = runTest {
        val log = mutableListOf<String>()
        val stack = CommandStack()
        val result = stack.execute(RecordingCommand("bad", log, failExecute = true), NoopTransactionPort)

        assertTrue(result.isFailure)
        assertFalse(stack.canUndo)
        assertTrue(log.isEmpty())
    }

    @Test
    fun compositeIsOneUndoStepAndUndoesInReverse() = runTest {
        val log = mutableListOf<String>()
        val stack = CommandStack()
        val composite = CompositeCommand(
            id = "composite",
            commands = listOf(
                RecordingCommand("a", log),
                RecordingCommand("b", log)
            )
        )

        assertTrue(stack.execute(composite, NoopTransactionPort).isSuccess)
        assertEquals(listOf("exec:a", "exec:b"), log)
        assertEquals(1, stack.size)

        assertTrue(stack.undo(NoopTransactionPort).isSuccess)
        assertEquals(listOf("exec:a", "exec:b", "undo:b", "undo:a"), log)
        assertFalse(stack.canUndo)
        assertTrue(stack.canRedo)
    }

    @Test
    fun redoClearsWhenANewCommandArrives() = runTest {
        val log = mutableListOf<String>()
        val stack = CommandStack()
        stack.execute(RecordingCommand("a", log), NoopTransactionPort)
        stack.undo(NoopTransactionPort)
        assertTrue(stack.canRedo)

        stack.execute(RecordingCommand("b", log), NoopTransactionPort)
        assertFalse(stack.canRedo)
    }
}
