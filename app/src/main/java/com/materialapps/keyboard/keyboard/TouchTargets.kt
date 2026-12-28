package com.materialapps.keyboard.keyboard

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.widget.FrameLayout
import kotlin.math.max

/** A FrameLayout whose hit rectangle (accessibility/delegate metadata) is at least [minTouch] px in each
 * dimension, centred on its drawn bounds, without changing the layout it occupies or how it draws. Real touch
 * routing adds the expanded band in [StripView] and [KeyboardView] because ViewGroup hit testing uses the
 * child's real bounds. */
internal class TouchFrameLayout(context: Context, private val minTouch: Int = 0) : FrameLayout(context) {
    override fun getHitRect(outRect: Rect) {
        super.getHitRect(outRect)
        if (minTouch <= 0) return
        val extraX = max(0, minTouch - outRect.width())
        val extraY = max(0, minTouch - outRect.height())
        outRect.left -= extraX / 2
        outRect.right += extraX - extraX / 2
        outRect.top -= extraY / 2
        outRect.bottom += extraY - extraY / 2
    }
}

/** The drawn bounds of [view] in [root]'s local coordinates, following parents' positions and translation.
 * Returns false when [view] or an ancestor is not visible. */
internal fun boundsInRoot(view: View, root: View, outRect: Rect): Boolean {
    if (!view.isShown || view.width <= 0 || view.height <= 0) return false
    var x = 0f
    var y = 0f
    var current: View? = view
    while (current != null && current !== root) {
        x += current.x
        y += current.y
        current = current.parent as? View
    }
    val left = x.toInt()
    val top = y.toInt()
    outRect.set(left, top, left + view.width, top + view.height)
    return true
}

/** The expanded (at least [minTouch] px in each dimension, centred) bounds of [view] in [root]'s local
 * coordinates. Returns false when [view] is not visible. */
internal fun expandedBoundsIn(view: View, root: View, minTouch: Int, outRect: Rect): Boolean {
    if (!boundsInRoot(view, root, outRect)) return false
    val extraX = max(0, minTouch - outRect.width())
    val extraY = max(0, minTouch - outRect.height())
    outRect.left -= extraX / 2
    outRect.right += extraX - extraX / 2
    outRect.top -= extraY / 2
    outRect.bottom += extraY - extraY / 2
    return true
}
