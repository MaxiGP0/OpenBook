package io.github.maxigp0.openbook.data.db

import java.util.concurrent.locks.ReentrantReadWriteLock

/**
 * Shared write barrier. Commands take the read side (many writers still go
 * through one executor); backup/restore take the write side and block new
 * commands. The editor sees SaveState.Blocked instead of queueing ink.
 */
class WriteBarrier {
    private val lock = ReentrantReadWriteLock()

    val isExclusive: Boolean get() = lock.isWriteLocked

    suspend fun <T> tryShared(block: suspend () -> T): T? {
        val read = lock.readLock()
        if (!read.tryLock()) return null
        return try {
            block()
        } finally {
            read.unlock()
        }
    }

    suspend fun <T> exclusive(block: suspend () -> T): T {
        val write = lock.writeLock()
        write.lock()
        return try {
            block()
        } finally {
            write.unlock()
        }
    }
}
