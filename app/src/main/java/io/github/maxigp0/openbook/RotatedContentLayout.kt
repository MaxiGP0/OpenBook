package io.github.maxigp0.openbook

import android.content.Context
import android.graphics.PointF
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout

/**
 * Hosts the app's single content view and rotates it 90° counter-clockwise.
 *
 * The display stays in landscape so the digitizer keeps its best stylus
 * behaviour, while the UI is laid out and shown in portrait, matching the
 * physical hold of the tablet.
 */
class RotatedContentLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    init {
        clipChildren = false
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(width, height)
        val child = getChildAt(0) ?: return
        if (width == 0 || height == 0) return
        child.measure(
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val width = r - l
        val height = b - t
        val child = getChildAt(0) ?: return
        child.layout(0, 0, height, width)
        child.pivotX = 0f
        child.pivotY = 0f
        child.rotation = -90f
        child.translationX = 0f
        child.translationY = height.toFloat()
    }
}

/**
 * Position of this view inside the rotated app content. Touch coordinates
 * received by the view are already expressed in that space, because the shell
 * applies the inverse transform before dispatching.
 */
fun View.offsetInRotatedContent(out: PointF = PointF()): PointF {
    var x = 0f
    var y = 0f
    var current: View = this
    while (true) {
        val parent = current.parent as? View ?: break
        if (parent is RotatedContentLayout) break
        x += current.left + current.translationX
        y += current.top + current.translationY
        current = parent
    }
    out.set(x, y)
    return out
}
