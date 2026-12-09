package io.github.maxigp0.openbook.diag

class PerformanceMonitor(private val capacity: Int = 240) {
    private val frames = ArrayDeque<Float>()
    private var dropped = 0L

    fun recordFrame(frameMs: Float) {
        if (frameMs <= 0f) return
        frames.addLast(frameMs)
        while (frames.size > capacity) frames.removeFirst()
        if (frameMs > 16.6f) dropped++
    }

    fun p95(): Float {
        if (frames.isEmpty()) return 0f
        val sorted = frames.sorted()
        val index = (kotlin.math.ceil(sorted.size * 0.95).toInt() - 1).coerceIn(0, sorted.size - 1)
        return sorted[index]
    }

    fun droppedFrames(): Long = dropped

    fun reset() {
        frames.clear()
        dropped = 0
    }
}
