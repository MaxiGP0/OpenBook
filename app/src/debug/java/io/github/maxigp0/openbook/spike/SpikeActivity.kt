package io.github.maxigp0.openbook.spike

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import java.util.Locale

/**
 * Debug-only Phase 0A harness. The script starts it with extras to run the
 * automated measurements; a human can also drive every scenario from the
 * control strip. It is excluded from release because it lives in src/debug.
 */
class SpikeActivity : Activity() {

    private lateinit var harness: SpikeHarness
    private lateinit var metrics: SpikeMetrics
    private lateinit var canvas: PageCanvasView
    private lateinit var overlay: PerformanceOverlay
    private lateinit var layerButton: Button
    private lateinit var zoomButton: Button
    private lateinit var renderScaleButton: Button
    private lateinit var toolButton: Button
    private lateinit var inputButton: Button
    private lateinit var palmButton: Button
    private lateinit var autoWriteButton: Button
    private lateinit var scrollButton: Button
    private lateinit var thresholdLabel: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val memoryInfo = Debug.MemoryInfo()
    private var tick = 0
    private var scenarioSeed = 42L
    private var activityStartMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activityStartMs = SystemClock.uptimeMillis()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )

        metrics = SpikeMetrics()
        val harnessStart = SystemClock.uptimeMillis()
        harness = SpikeHarness()
        metrics.harnessGenMs = SystemClock.uptimeMillis() - harnessStart
        canvas = PageCanvasView(this)
        overlay = PerformanceOverlay(this)
        canvas.bind(harness, metrics)
        overlay.metrics = metrics
        overlay.budget = canvas.budget
        overlay.harness = harness
        overlay.canvasView = canvas
        canvas.onAutoWriteComplete = { label ->
            Log.i(TAG_METRICS, "AUTOWRITE $label")
            autoWriteButton.text = "60s write"
        }

        setContentView(buildRoot())
        updateButtons()

        val processStart = Process.getStartUptimeMillis()
        canvas.post {
            val now = SystemClock.uptimeMillis()
            metrics.coldStartMs = if (processStart > 0L) now - processStart else -1L
            metrics.firstPageMs = now - activityStartMs
            Log.i(
                TAG_METRICS,
                "FIRST_FRAME coldStartMs=${metrics.coldStartMs} firstPageMs=${metrics.firstPageMs}"
            )
        }
        handleIntentExtras(intent)
        handler.post(uiTick)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentExtras(intent)
    }

    override fun onPause() {
        super.onPause()
        canvas.stopAutoWrite()
        canvas.stopAutoScroll()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        canvas.release()
        super.onDestroy()
    }

    private fun buildRoot(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF181A1F.toInt())
        }

        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(2))
        }
        scroll.addView(
            row,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        autoWriteButton = addButton(row, "60s write") {
            if (canvas.isAutoWriteActive) {
                canvas.stopAutoWrite()
                autoWriteButton.text = "60s write"
            } else {
                canvas.startAutoWrite(60_000L)
                autoWriteButton.text = "Stop write"
            }
        }
        scrollButton = addButton(row, "Scroll") {
            if (canvas.isAutoScrollActive) {
                canvas.stopAutoScroll()
                scrollButton.text = "Scroll"
            } else {
                canvas.startAutoScroll(20_000L)
                scrollButton.text = "Stop scroll"
            }
        }
        addButton(row, "Append") { canvas.appendPage() }
        layerButton = addButton(row, "5 capas") {
            harness.layerLimit = if (harness.layerLimit == SpikeConfig.LAYER_COUNT) 3 else SpikeConfig.LAYER_COUNT
            canvas.onHarnessChanged()
            updateButtons()
        }
        zoomButton = addButton(row, "Zoom 1x") {
            val next = when {
                canvas.zoom < 1.5f -> 2f
                canvas.zoom < 3f -> 4f
                else -> 1f
            }
            canvas.setZoom(next)
            updateButtons()
        }
        renderScaleButton = addButton(row, "Scale 100") {
            canvas.setRenderScale(if (canvas.renderScalePercent == 100) 75 else 100)
            updateButtons()
        }
        addButton(row, "Stress 92MB") { canvas.runStressTest() }
        addButton(row, "Highlighter") { canvas.runHighlighterTest() }
        addButton(row, "Rebuild") { canvas.runRebuildTest() }
        addButton(row, "Page 1") { canvas.scrollToPage(0) }
        addButton(row, "Regen") {
            scenarioSeed++
            harness.regenerate(scenarioSeed)
            canvas.onHarnessChanged()
            canvas.scrollToPage(0)
        }
        toolButton = addButton(row, "Tool: PEN") {
            harness.tool = if (harness.tool == Tool.PEN) Tool.HIGHLIGHTER else Tool.PEN
            updateButtons()
        }
        inputButton = addButton(row, "Log input: OFF") {
            harness.setInputLog(!harness.inputLogEnabled)
            updateButtons()
        }
        palmButton = addButton(row, "Palm filter: ON") {
            harness.setPalmFilter(!harness.palmFilterEnabled)
            updateButtons()
        }

        thresholdLabel = TextView(this).apply {
            text = "thr 0.12"
            setTextColor(Color.WHITE)
            textSize = 11f
            setPadding(dp(8), 0, dp(4), 0)
        }
        row.addView(thresholdLabel)
        val threshold = SeekBar(this).apply {
            max = 39
            progress = 11
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = (progress + 1) / 100f
                    canvas.palmThreshold = value
                    thresholdLabel.text = String.format(Locale.US, "thr %.2f", value)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit

                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        row.addView(
            threshold,
            LinearLayout.LayoutParams(dp(180), LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        val frame = FrameLayout(this)
        frame.addView(
            canvas,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        frame.addView(
            overlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        root.addView(
            frame,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        return root
    }

    private fun addButton(row: LinearLayout, text: String, action: () -> Unit): Button {
        val button = Button(this).apply {
            this.text = text
            textSize = 11f
            isAllCaps = false
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { action() }
        }
        row.addView(
            button,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(4) }
        )
        return button
    }

    private fun updateButtons() {
        layerButton.text = if (harness.layerLimit == SpikeConfig.LAYER_COUNT) "5 capas" else "3 capas"
        zoomButton.text = String.format(Locale.US, "Zoom %.0fx", canvas.zoom)
        renderScaleButton.text = "Scale ${canvas.renderScalePercent}"
        toolButton.text = "Tool: ${if (harness.tool == Tool.PEN) "PEN" else "HL"}"
        inputButton.text = if (harness.inputLogEnabled) "Log input: ON" else "Log input: OFF"
        palmButton.text = if (harness.palmFilterEnabled) "Palm filter: ON" else "Palm filter: OFF"
        autoWriteButton.text = if (canvas.isAutoWriteActive) "Stop write" else "60s write"
        scrollButton.text = if (canvas.isAutoScrollActive) "Stop scroll" else "Scroll"
    }

    private fun handleIntentExtras(intent: Intent) {
        val layers = intent.getIntExtra(EXTRA_LAYERS, SpikeConfig.LAYER_COUNT)
        if (layers == 3) {
            harness.layerLimit = 3
            canvas.onHarnessChanged()
        }
        if (intent.getBooleanExtra(EXTRA_INPUTLOG, false)) {
            harness.setInputLog(true)
        }
        val zoom = intent.getFloatExtra(EXTRA_ZOOM, 0f)
        if (zoom >= 1f) {
            canvas.setZoom(zoom)
        }
        val renderScale = intent.getIntExtra(EXTRA_RENDERSCALE, 100)
        if (renderScale in 50..200) {
            canvas.setRenderScale(renderScale)
        }
        if (intent.getBooleanExtra(EXTRA_AUTOWRITE, false)) {
            val seconds = intent.getIntExtra(EXTRA_AUTOWRITE_SECONDS, 60)
            canvas.postDelayed({ canvas.startAutoWrite(seconds * 1000L) }, 1_200L)
        }
        if (intent.getBooleanExtra(EXTRA_AUTOSCROLL, false)) {
            canvas.postDelayed({ canvas.startAutoScroll(20_000L) }, 1_200L)
        }
        if (intent.getBooleanExtra(EXTRA_STRESS, false)) {
            canvas.postDelayed({ canvas.runStressTest() }, 1_500L)
        }
        if (intent.getBooleanExtra(EXTRA_HIGHLIGHTER, false)) {
            canvas.postDelayed({ canvas.runHighlighterTest() }, 1_500L)
        }
        if (intent.getBooleanExtra(EXTRA_REBUILD, false)) {
            canvas.postDelayed({ canvas.runRebuildTest() }, 1_500L)
        }
        updateButtons()
    }

    private val uiTick = object : Runnable {
        override fun run() {
            Debug.getMemoryInfo(memoryInfo)
            metrics.pssKb = memoryInfo.totalPss.toLong()
            tick++
            if (tick % 5 == 0) {
                val extra = String.format(
                    Locale.US,
                    "cachePages=%d zoom=%.2f layers=%d tool=%s threshold=%.2f inputLog=%s page=%d totalStrokes=%d",
                    canvas.cacheEntries(),
                    canvas.zoom,
                    harness.layerLimit,
                    harness.tool.name,
                    canvas.palmThreshold,
                    if (harness.inputLogEnabled) 1 else 0,
                    canvas.currentPageIndex() + 1,
                    harness.totalStrokeCount()
                )
                Log.i(TAG_METRICS, metrics.summaryLine(canvas.budget, canvas.cacheEntries(), extra))
            }
            overlay.refresh()
            handler.postDelayed(this, 1_000L)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_AUTOWRITE = "autowrite"
        const val EXTRA_AUTOWRITE_SECONDS = "autowrite_seconds"
        const val EXTRA_AUTOSCROLL = "autoscroll"
        const val EXTRA_STRESS = "stress"
        const val EXTRA_HIGHLIGHTER = "highlighter"
        const val EXTRA_REBUILD = "rebuild"
        const val EXTRA_INPUTLOG = "inputlog"
        const val EXTRA_LAYERS = "layers"
        const val EXTRA_ZOOM = "zoom"
        const val EXTRA_RENDERSCALE = "renderscale"

        const val TAG_METRICS = "OpenBookSpikeMetrics"
    }
}
