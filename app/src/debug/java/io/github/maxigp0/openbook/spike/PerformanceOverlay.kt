package io.github.maxigp0.openbook.spike

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import java.util.Locale

/**
 * Debug overlay: frame percentiles, PSS, bitmap budget, cache and contact
 * counters. It is not clickable, so touches fall through to the canvas.
 */
class PerformanceOverlay @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var metrics: SpikeMetrics? = null
    var budget: BitmapBudget? = null
    var harness: SpikeHarness? = null
    var canvasView: PageCanvasView? = null

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xD9101418.toInt()
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE8EAED.toInt()
        textSize = 20f * resources.displayMetrics.density
        typeface = Typeface.MONOSPACE
    }
    private val box = RectF()
    private val lines = ArrayList<String>(12)

    init {
        isClickable = false
        isFocusable = false
    }

    fun refresh() = invalidate()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val m = metrics ?: return
        val b = budget ?: return
        val h = harness
        val view = canvasView
        val lineHeight = textPaint.textSize * 1.25f
        val padding = 12f * resources.displayMetrics.density

        lines.clear()
        lines.add(
            String.format(
                Locale.US,
                "OpenBook 0A  cold %.0f ms  first page %.0f ms  PSS %.0f MB",
                m.coldStartMs.coerceAtLeast(0),
                m.firstPageMs.coerceAtLeast(0),
                m.pssKb / 1024f
            )
        )
        lines.add(
            String.format(
                Locale.US,
                "frame p50/p95 %.1f/%.1f ms  draw p95 %.1f ms  fps %.0f",
                m.frameP50(),
                m.frameP95(),
                m.drawP95(),
                if (m.frameAvg() > 0f) 1000f / m.frameAvg() else 0f
            )
        )
        lines.add(
            String.format(
                Locale.US,
                "bitmaps %.1f/72 + %.1f/20 MB  peak %.1f+%.1f  cache %d pages",
                b.contentUsedBytes() / MB,
                b.transientUsedBytes() / MB,
                b.contentPeakBytes() / MB,
                b.transientPeakBytes() / MB,
                view?.cacheEntries() ?: 0
            )
        )
        lines.add(
            String.format(
                Locale.US,
                "commit p50/p95 %.1f/%.1f  first ink p95 %.1f  rebuild p95 %.1f",
                m.commitP50(),
                m.commitP95(),
                m.firstInkP95(),
                m.rebuildP95()
            )
        )
        lines.add(
            String.format(
                Locale.US,
                "page %d/%d  zoom %.2fx  layers %d  tool %s  misses %d",
                (view?.currentPageIndex() ?: 0) + 1,
                h?.pageCount ?: 0,
                view?.zoom ?: 1f,
                h?.layerLimit ?: 0,
                h?.tool?.name ?: "?",
                m.cacheMisses
            )
        )
        lines.add(
            String.format(
                Locale.US,
                "contacts ok %d  palm %d  nav %d  threshold %.2f  log %s",
                h?.acceptedContacts ?: 0L,
                h?.rejectedContacts ?: 0L,
                h?.navigateContacts ?: 0L,
                view?.palmThreshold ?: 0f,
                if (h?.inputLogEnabled == true) "ON" else "OFF"
            )
        )
        val sample = h?.lastSample
        if (sample != null) {
            lines.add(
                String.format(
                    Locale.US,
                    "last size %.3f major %.1f minor %.1f press %.2f tool %d -> %s",
                    sample.size,
                    sample.major,
                    sample.minor,
                    sample.pressure,
                    sample.toolType,
                    sample.decision.name
                )
            )
        }
        val stress = m.stress
        lines.add(
            String.format(
                Locale.US,
                "stress %s  highlighter %s ms  append p95 %.1f",
                stress?.message ?: "not run",
                if (m.highlighterMs >= 0) m.highlighterMs.toString() else "not run",
                m.appendP95()
            )
        )
        if (m.autoWriteLabel.isNotEmpty()) lines.add(m.autoWriteLabel)

        val boxWidth = (width - 2f * padding).coerceAtMost(900f * resources.displayMetrics.density)
        val boxHeight = padding * 2f + lines.size * lineHeight
        box.set(padding, padding, padding + boxWidth, padding + boxHeight)
        canvas.drawRoundRect(box, 12f, 12f, backgroundPaint)

        var y = padding + textPaint.textSize
        for (line in lines) {
            canvas.drawText(line, padding + 8f, y, textPaint)
            y += lineHeight
        }
    }

    private companion object {
        const val MB = 1024f * 1024f
    }
}
