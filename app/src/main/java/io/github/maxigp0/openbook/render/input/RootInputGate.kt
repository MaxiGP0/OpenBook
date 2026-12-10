package io.github.maxigp0.openbook.render.input

import android.app.Activity
import android.content.Context
import android.view.MotionEvent
import android.view.Window
import android.view.accessibility.AccessibilityManager
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.Rect
import io.github.maxigp0.openbook.domain.policy.PalmPolicy

/**
 * Root-level touch gate. It wraps Window.Callback.dispatchTouchEvent, so palm
 * contacts are discarded before Compose or the canvas sees them. Chrome gets
 * only small/short taps; canvas contacts are classified by PalmArbiter.
 */
class RootInputGate(
    private val policyProvider: () -> PalmPolicy = { PalmPolicy() },
    var palmFilterEnabled: Boolean = true
) {
    private var originalCallback: Window.Callback? = null
    private var wrapper: Window.Callback? = null
    private var chromeBounds: (() -> Rect)? = null
    private var canvasBounds: (() -> Rect)? = null
    private var accessibilityBypass = false
    private var suppressChromeGesture = false
    private var lastDecisionValue: RoutingDecision? = null
    private var canvasArbiter: PalmArbiter? = null

    fun attach(
        activity: Activity,
        chromeBounds: () -> Rect,
        canvasBounds: () -> Rect
    ) {
        detach(activity)
        this.chromeBounds = chromeBounds
        this.canvasBounds = canvasBounds
        val original = activity.window.callback
        val gate = this
        canvasArbiter = null
        val wrapped = object : Window.Callback by original {
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                if (gate.accessibilityBypass || gate.touchExploration(activity)) {
                    return original.dispatchTouchEvent(event)
                }
                val point = Point(event.rawX, event.rawY)
                val chrome = gate.chromeBounds?.invoke()
                val canvas = gate.canvasBounds?.invoke()
                val surface = when {
                    chrome?.contains(point) == true -> Surface.CHROME
                    canvas?.contains(point) == true -> Surface.CANVAS
                    else -> null
                }
                when (surface) {
                    Surface.CHROME -> {
                        if (gate.suppressChromeGesture) {
                            if (event.actionMasked == MotionEvent.ACTION_UP ||
                                event.actionMasked == MotionEvent.ACTION_CANCEL
                            ) {
                                gate.suppressChromeGesture = false
                            }
                            return true
                        }
                        var largePalm = false
                        if (gate.palmFilterEnabled) {
                            for (index in 0 until event.pointerCount) {
                                if (event.getToolType(index) == MotionEvent.TOOL_TYPE_STYLUS) {
                                    continue
                                }
                                if (event.getSize(index) >= gate.policyProvider().rejectThreshold) {
                                    largePalm = true
                                    break
                                }
                            }
                        }
                        if (largePalm) {
                            if (event.actionMasked == MotionEvent.ACTION_DOWN ||
                                event.actionMasked == MotionEvent.ACTION_POINTER_DOWN
                            ) {
                                gate.suppressChromeGesture = true
                            }
                            gate.lastDecisionValue = RoutingDecision.DISCARD
                            return true
                        }
                        gate.lastDecisionValue = RoutingDecision.UI
                    }

                    Surface.CANVAS -> {
                        val arbiter = gate.canvasArbiter ?: PalmArbiter(
                            gate.policyProvider(),
                            Surface.CANVAS,
                            gate.palmFilterEnabled
                        ).also { gate.canvasArbiter = it }
                        val decision = arbiter.onTouch(event)
                        gate.lastDecisionValue = decision
                        if (event.actionMasked == MotionEvent.ACTION_UP ||
                            event.actionMasked == MotionEvent.ACTION_CANCEL
                        ) {
                            gate.canvasArbiter = null
                        }
                        if (decision == RoutingDecision.DISCARD) return true
                    }

                    Surface.LIBRARY, null -> Unit
                }
                return original.dispatchTouchEvent(event)
            }
        }
        activity.window.callback = wrapped
        originalCallback = original
        wrapper = wrapped
    }

    fun detach(activity: Activity) {
        if (wrapper != null && activity.window.callback === wrapper) {
            activity.window.callback = originalCallback
        }
        wrapper = null
        originalCallback = null
        canvasArbiter = null
    }

    fun setAccessibilityBypass(enabled: Boolean) {
        accessibilityBypass = enabled
    }

    fun lastDecision(): RoutingDecision? = lastDecisionValue

    fun classify(surface: Surface, size: Float): RoutingDecision {
        if (!palmFilterEnabled) return RoutingDecision.UI
        if (surface == Surface.CHROME) {
            return if (size >= policyProvider().rejectThreshold) {
                RoutingDecision.DISCARD
            } else {
                RoutingDecision.UI
            }
        }
        return if (surface == Surface.CANVAS && size >= policyProvider().rejectThreshold) {
            RoutingDecision.DISCARD
        } else {
            RoutingDecision.CANVAS
        }
    }

    private fun touchExploration(activity: Activity): Boolean {
        val manager = activity.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        return manager?.isTouchExplorationEnabled == true
    }
}
