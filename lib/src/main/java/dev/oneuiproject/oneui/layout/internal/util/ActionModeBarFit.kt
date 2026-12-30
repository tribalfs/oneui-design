package dev.oneuiproject.oneui.layout.internal.util

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.navigation.NavigationBarMenuView

/**
 * Gives the action mode's bottom [bar] one slot fewer, down to [MIN_SLOTS], while a label in it is cut.
 *
 * The bar splits its width evenly between its slots (the actions and More). On a Galaxy Z Fold5's cover screen
 * (344dp), four slots of about 80dp cut "Change date" short. With a lower item count, SESL moves the last actions
 * under More, so their labels stay whole.
 *
 * The bar is checked just before it draws. A cut label rebuilds it with a slot fewer and skips that frame, so the cut
 * bar never shows. The bar's own count comes back with each new action mode ([reset]), and when [host] grows wider
 * than when it was capped (an unfold, a wider pop-up or split). The next frame then fits the bar again.
 */
internal class ActionModeBarFit(private val bar: BottomNavigationView, private val host: View) {
    private val fullCount = bar.maxItemCount
    private var cap = fullCount

    /** The [host]'s width when the bar was capped, 0 while it isn't. */
    private var cappedAtWidth = 0

    /** Laid out since the last check: new labels, slots or room. Frames in between cost nothing. */
    private var laidOut = false

    private val preDrawListener = ViewTreeObserver.OnPreDrawListener { fit() }

    init {
        bar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> laidOut = true }
        bar.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnPreDrawListener(preDrawListener)
            override fun onViewDetachedFromWindow(v: View) = v.viewTreeObserver.removeOnPreDrawListener(preDrawListener)
        })
        if (bar.isAttachedToWindow) bar.viewTreeObserver.addOnPreDrawListener(preDrawListener)
    }

    /** Gives the bar its own count back, for a new action mode. */
    fun reset() {
        cappedAtWidth = 0
        setCap(fullCount)
    }

    /** Returns false to skip the frame after rebuilding the bar. */
    private fun fit(): Boolean {
        if (!laidOut || !bar.isShown || bar.width == 0 || bar.isLayoutRequested) return true
        laidOut = false
        if (cappedAtWidth != 0 && host.width > cappedAtWidth) {
            reset()
            return false
        }
        val menuView = bar.menuViewGroup
        val slots = menuView.children.count { it.isVisible }
        if (slots <= MIN_SLOTS || menuView.children.none { it.isVisible && it.hasCutLabel() }) return true
        if (cappedAtWidth == 0) cappedAtWidth = host.width
        setCap(slots - 1)
        return false
    }

    @SuppressLint("RestrictedApi")
    private fun setCap(count: Int) {
        if (cap == count) return
        cap = count
        bar.setMaxItemCount(count)
        (bar.menuViewGroup as? NavigationBarMenuView)?.buildMenuView()
    }

    /** Labels are single lines ending in "…" when they don't fit. */
    private fun View.hasCutLabel(): Boolean = when {
        !isVisible -> false
        this is TextView -> layout?.let { it.lineCount > 0 && it.getEllipsisCount(it.lineCount - 1) > 0 } == true
        this is ViewGroup -> children.any { it.hasCutLabel() }
        else -> false
    }

    private companion object {
        /** The fewest slots the bar drops to; past that a label stays cut. */
        const val MIN_SLOTS = 3
    }
}
