package dev.oneuiproject.oneui.navigation

import android.view.View
import android.view.ViewTreeObserver

/**
 * Calls [onShown] in the first frame a new destination's [content] shows.
 *
 * Its first frame after attaching isn't drawn: a fragment transition starting with it sets its first values
 * (a fade-through's zero alpha) in that same pass. Then it waits while the content is fully transparent,
 * which a fade-through keeps it until the previous destination has faded out. So the destination's app bar
 * (title, hidden or shown) changes when nothing of the previous destination is left to show it over.
 * Without a transition, that is the content's first drawn frame.
 */
internal class FirstShownFrame(
    private val root: View,
    private val content: () -> View?,
    private val onShown: () -> Unit
) : ViewTreeObserver.OnPreDrawListener {
    private var observer: ViewTreeObserver? = null
    private var attachedFrames = 0
    /** Already laid out (and drawn): any transition has started with it. */
    private var drawnBefore = false
    private var done = false
    private val timeout = Runnable { finish() }

    fun start() {
        drawnBefore = content()?.let { it.isAttachedToWindow && it.isLaidOut } == true
        observer = root.viewTreeObserver.also { it.addOnPreDrawListener(this) }
        root.postDelayed(timeout, MAX_WAIT_MS)
    }

    fun cancel() {
        done = true
        observer?.takeIf { it.isAlive }?.removeOnPreDrawListener(this)
        observer = null
        // Set up before the root was attached, the listener moved to the window's observer.
        root.viewTreeObserver.takeIf { it.isAlive }?.removeOnPreDrawListener(this)
        root.removeCallbacks(timeout)
    }

    override fun onPreDraw(): Boolean {
        if (done) {
            root.viewTreeObserver.takeIf { it.isAlive }?.removeOnPreDrawListener(this)
            return true
        }
        val view = content()
        if (view == null || !view.isAttachedToWindow) return true
        if (attachedFrames++ == 0 && !drawnBefore) return false
        if (!isShowing(view)) return true
        finish()
        // The new title needs a layout, and the app bar's new state (applied in this pass or the next) one
        // more: draw them together.
        return false
    }

    private fun finish() {
        if (done) return
        cancel()
        onShown()
    }

    companion object {
        /** A destination that stays transparent this long gets its app bar anyway. */
        const val MAX_WAIT_MS = 2_000L

        fun isShowing(content: View) = content.alpha > 0f
    }
}
