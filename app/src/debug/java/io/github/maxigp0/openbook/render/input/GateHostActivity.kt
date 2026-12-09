package io.github.maxigp0.openbook.render.input

import android.app.Activity
import android.view.MotionEvent

/**
 * Debug-only host used by instrumented input tests to inspect Window.Callback
 * dispatch. It is not exported and is absent from release builds.
 */
class GateHostActivity : Activity() {
    var forwardedTouch = false

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        forwardedTouch = true
        return super.dispatchTouchEvent(ev)
    }
}
