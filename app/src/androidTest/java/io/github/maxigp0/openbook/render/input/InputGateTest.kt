package io.github.maxigp0.openbook.render.input

import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.maxigp0.openbook.domain.model.Rect
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InputGateTest {
    private val chrome = Rect(0f, 0f, 800f, 220f)
    private val canvas = Rect(0f, 220f, 800f, 1280f)

    @Test
    fun palmOnChromeIsDiscardedBeforeTheWindow() {
        ActivityScenario.launch(GateHostActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val gate = RootInputGate()
                gate.attach(activity, { chrome }, { canvas })
                activity.forwardedTouch = false
                val handled = activity.window.callback.dispatchTouchEvent(
                    event(MotionEvent.ACTION_DOWN, 400f, 100f, 0.35f)
                )
                assertTrue(handled)
                assertFalse(activity.forwardedTouch)
                gate.detach(activity)
            }
        }
    }

    @Test
    fun smallTapOnChromeReachesTheWindow() {
        ActivityScenario.launch(GateHostActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val gate = RootInputGate()
                gate.attach(activity, { chrome }, { canvas })
                activity.forwardedTouch = false
                activity.window.callback.dispatchTouchEvent(
                    event(MotionEvent.ACTION_DOWN, 400f, 100f, 0.03f)
                )
                assertTrue(activity.forwardedTouch)
                assertEqualsDecision(RoutingDecision.UI, gate)
                gate.detach(activity)
            }
        }
    }

    @Test
    fun palmOnCanvasIsDiscardedBeforeTheCanvas() {
        ActivityScenario.launch(GateHostActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val gate = RootInputGate()
                gate.attach(activity, { chrome }, { canvas })
                activity.forwardedTouch = false
                val handled = activity.window.callback.dispatchTouchEvent(
                    event(MotionEvent.ACTION_DOWN, 400f, 700f, 0.40f)
                )
                assertTrue(handled)
                assertFalse(activity.forwardedTouch)
                assertEqualsDecision(RoutingDecision.DISCARD, gate)
                gate.detach(activity)
            }
        }
    }

    @Test
    fun penOnCanvasReachesTheCanvas() {
        ActivityScenario.launch(GateHostActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val gate = RootInputGate()
                gate.attach(activity, { chrome }, { canvas })
                activity.forwardedTouch = false
                activity.window.callback.dispatchTouchEvent(
                    event(MotionEvent.ACTION_DOWN, 400f, 700f, 0.04f)
                )
                assertTrue(activity.forwardedTouch)
                assertEqualsDecision(RoutingDecision.CANVAS, gate)
                gate.detach(activity)
            }
        }
    }

    @Test
    fun palmDownOnChromeKeepsSuppressingUntilLift() {
        ActivityScenario.launch(GateHostActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val gate = RootInputGate()
                gate.attach(activity, { chrome }, { canvas })
                activity.forwardedTouch = false
                activity.window.callback.dispatchTouchEvent(
                    event(MotionEvent.ACTION_DOWN, 400f, 100f, 0.40f)
                )
                activity.window.callback.dispatchTouchEvent(
                    event(MotionEvent.ACTION_MOVE, 250f, 120f, 0.05f)
                )
                assertFalse(activity.forwardedTouch)
                activity.window.callback.dispatchTouchEvent(
                    event(MotionEvent.ACTION_UP, 250f, 120f, 0.05f)
                )
                assertFalse(activity.forwardedTouch)
                activity.window.callback.dispatchTouchEvent(
                    event(MotionEvent.ACTION_DOWN, 400f, 100f, 0.03f)
                )
                assertTrue(activity.forwardedTouch)
                gate.detach(activity)
            }
        }
    }

    private fun assertEqualsDecision(expected: RoutingDecision, gate: RootInputGate) {
        assertTrue("expected $expected but was ${gate.lastDecision()}", expected == gate.lastDecision())
    }

    private fun event(action: Int, x: Float, y: Float, size: Float): MotionEvent {
        val properties = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        )
        val coords = arrayOf(
            MotionEvent.PointerCoords().apply {
                this.x = x
                this.y = y
                pressure = 1f
                this.size = size
            }
        )
        return MotionEvent.obtain(
            0L,
            0L,
            action,
            1,
            properties,
            coords,
            0,
            0,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0
        )
    }
}
