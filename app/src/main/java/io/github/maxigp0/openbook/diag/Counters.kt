package io.github.maxigp0.openbook.diag

import java.util.concurrent.atomic.AtomicLong

class Counters {
    val contacts = AtomicLong()
    val strokesRendered = AtomicLong()
    val strokesConfirmed = AtomicLong()
    val commitLatencySumMs = AtomicLong()
    val commitLatencySamples = AtomicLong()
    val framesMissed = AtomicLong()
    val appendFailures = AtomicLong()
    val pageOperations = AtomicLong()
    val exports = AtomicLong()
    val backups = AtomicLong()
    val restores = AtomicLong()

    fun recordCommit(latencyMs: Long) {
        commitLatencySamples.incrementAndGet()
        commitLatencySumMs.addAndGet(latencyMs.coerceAtLeast(0))
    }

    fun snapshot(): Map<String, Long> = mapOf(
        "contacts" to contacts.get(),
        "strokes_rendered" to strokesRendered.get(),
        "strokes_confirmed" to strokesConfirmed.get(),
        "commit_latency_avg_ms" to if (commitLatencySamples.get() == 0L) {
            0L
        } else {
            commitLatencySumMs.get() / commitLatencySamples.get()
        },
        "frames_missed" to framesMissed.get(),
        "append_failures" to appendFailures.get(),
        "page_operations" to pageOperations.get(),
        "exports" to exports.get(),
        "backups" to backups.get(),
        "restores" to restores.get()
    )
}
