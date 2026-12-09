package io.github.maxigp0.openbook.spike

import java.util.Locale
import kotlin.math.roundToInt

data class StressResult(
    val contentPeakBytes: Long,
    val transientPeakBytes: Long,
    val contentRejected: Boolean,
    val transientRejected: Boolean,
    val durationMs: Long,
    val success: Boolean,
    val message: String
)

/**
 * Collects the Phase 0A measurements. Lists are capped so a long writing
 * session does not grow without bound; percentiles are computed only when the
 * overlay or the logcat summary asks for them.
 */
class SpikeMetrics {
    private val frameSamples = FloatArray(240)
    private var frameWrite = 0
    private var frameCount = 0

    private val firstInkSamples = ArrayList<Float>(512)
    private val commitSamples = ArrayList<Float>(512)
    private val drawSamples = ArrayList<Float>(512)
    private val rebuildSamples = ArrayList<Float>(128)
    private val appendSamples = ArrayList<Float>(64)

    var pssKb = 0L
    var coldStartMs = -1L
    var firstPageMs = -1L
    var harnessGenMs = -1L
    var lastRebuildAllocMs = -1f
    var lastRebuildDrawMs = -1f
    var cacheMisses = 0L
    var committedStrokes = 0L
    var stress: StressResult? = null
    var highlighterMs = -1L
    var manualRebuildMs = -1f
    var autoWriteLabel = ""
    var lastDrawMs = 0f

    fun recordFrame(ms: Float) {
        if (ms <= 0f || ms.isNaN()) return
        frameSamples[frameWrite] = ms
        frameWrite = (frameWrite + 1) % frameSamples.size
        if (frameCount < frameSamples.size) frameCount++
    }

    fun recordFirstInk(ms: Float) = addCapped(firstInkSamples, ms)

    fun recordCommit(ms: Float) = addCapped(commitSamples, ms)

    fun recordDraw(ms: Float) {
        lastDrawMs = ms
        addCapped(drawSamples, ms)
    }

    fun recordRebuild(ms: Float) = addCapped(rebuildSamples, ms)

    fun recordAppend(ms: Float) = addCapped(appendSamples, ms)

    fun frameP50(): Float = ringPercentile(0.5f)

    fun frameP95(): Float = ringPercentile(0.95f)

    fun frameAvg(): Float {
        if (frameCount == 0) return 0f
        var sum = 0f
        for (index in 0 until frameCount) sum += frameSamples[index]
        return sum / frameCount
    }

    fun drawP50(): Float = listPercentile(drawSamples, 0.5f)

    fun drawP95(): Float = listPercentile(drawSamples, 0.95f)

    fun firstInkP50(): Float = listPercentile(firstInkSamples, 0.5f)

    fun firstInkP95(): Float = listPercentile(firstInkSamples, 0.95f)

    fun commitP50(): Float = listPercentile(commitSamples, 0.5f)

    fun commitP95(): Float = listPercentile(commitSamples, 0.95f)

    fun rebuildP50(): Float = listPercentile(rebuildSamples, 0.5f)

    fun rebuildP95(): Float = listPercentile(rebuildSamples, 0.95f)

    fun appendP95(): Float = listPercentile(appendSamples, 0.95f)

    fun strokeCount(): Long = committedStrokes

    fun summaryLine(budget: BitmapBudget, cachePages: Int, extra: String = ""): String {
        val stressResult = stress
        val stressOk = stressResult?.success?.toString() ?: "none"
        return String.format(
            Locale.US,
            "METRICS coldStartMs=%d firstPageMs=%d pssKb=%d frameP50=%.1f frameP95=%.1f " +
                "drawP50=%.1f drawP95=%.1f commitP50=%.1f commitP95=%.1f " +
                "firstInkP50=%.1f firstInkP95=%.1f rebuildP50=%.1f rebuildP95=%.1f " +
                "rebuildAllocMs=%.1f rebuildDrawMs=%.1f appendP95=%.1f " +
                "contentUsedMb=%.1f contentPeakMb=%.1f " +
                "transientUsedMb=%.1f transientPeakMb=%.1f cachePages=%d stressOk=%s " +
                "highlighterMs=%d harnessGenMs=%d committedStrokes=%d cacheMisses=%d %s",
            coldStartMs,
            firstPageMs,
            pssKb,
            frameP50(),
            frameP95(),
            drawP50(),
            drawP95(),
            commitP50(),
            commitP95(),
            firstInkP50(),
            firstInkP95(),
            rebuildP50(),
            rebuildP95(),
            lastRebuildAllocMs,
            lastRebuildDrawMs,
            appendP95(),
            budget.contentUsedBytes() / MB,
            budget.contentPeakBytes() / MB,
            budget.transientUsedBytes() / MB,
            budget.transientPeakBytes() / MB,
            cachePages,
            stressOk,
            highlighterMs,
            harnessGenMs,
            committedStrokes,
            cacheMisses,
            extra
        )
    }

    private fun addCapped(list: ArrayList<Float>, value: Float) {
        if (value < 0f || value.isNaN()) return
        list.add(value)
        if (list.size > 512) list.removeAt(0)
    }

    private fun ringPercentile(percentile: Float): Float {
        if (frameCount == 0) return 0f
        val copy = frameSamples.copyOf(frameCount)
        copy.sort()
        val index = ((copy.size - 1) * percentile).roundToInt().coerceIn(0, copy.size - 1)
        return copy[index]
    }

    private fun listPercentile(values: List<Float>, percentile: Float): Float {
        if (values.isEmpty()) return 0f
        val copy = FloatArray(values.size) { values[it] }
        copy.sort()
        val index = ((copy.size - 1) * percentile).roundToInt().coerceIn(0, copy.size - 1)
        return copy[index]
    }

    private companion object {
        const val MB = 1024.0 * 1024.0
    }
}
