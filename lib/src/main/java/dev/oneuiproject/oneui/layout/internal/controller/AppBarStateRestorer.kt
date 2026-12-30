package dev.oneuiproject.oneui.layout.internal.controller

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.ktx.isDescendantOf
import dev.oneuiproject.oneui.navigation.FirstShownFrame

/** Serializes navigation and pager restoration for one shared app bar. */
internal class AppBarStateRestorer private constructor(private val layout: ToolbarLayout) {
    private var owner: Any? = null
    private var pending: RestoreAppBarState? = null
    private var contentSource: (() -> View?)? = null
    private var requestedHidden: Boolean? = null
    private val navigationScopes = linkedMapOf<Any, () -> View?>()
    private var navigationOwner: Any? = null

    fun owns(token: Any): Boolean = owner === token
    fun isPending(): Boolean = pending?.isPending() == true
    fun currentContent(): View? = contentSource?.invoke()
    fun hasContentOwner(): Boolean = owner != null
    fun isRestoringSavedState(): Boolean = isPending() && requestedHidden != null

    fun registerNavigation(token: Any, content: () -> View?) {
        navigationScopes[token] = content
    }

    fun unregisterNavigation(token: Any) {
        navigationScopes.remove(token)
        if (navigationOwner === token) navigationOwner = navigationScopes.keys.lastOrNull()
        cancel(token)
    }

    fun isInCurrentDestination(view: View): Boolean {
        val scope = navigationScopes[navigationOwner] ?: return navigationScopes.isEmpty()
        val content = scope() ?: return false // The incoming fragment has not committed yet.
        return content === view || (content is ViewGroup && view.isDescendantOf(content))
    }

    /**
     * Like [restore], but the saved state is applied in the destination's first shown frame (see
     * [dev.oneuiproject.oneui.navigation.FirstShownFrame]): the content area moves with the app bar, and the
     * previous destination, still fading out in it, would jump by the app bar's height.
     */
    fun restoreNavigation(token: Any, content: () -> View?, hidden: Boolean?, onRestored: () -> Unit) {
        navigationOwner = token
        restore(token, content, hidden, animate = false, waitUntilShown = true, onRestored = onRestored)
    }

    fun restore(token: Any, content: () -> View?, hidden: Boolean?, onRestored: () -> Unit) =
        restore(token, content, hidden, false, onRestored)

    fun restore(
        token: Any,
        content: () -> View?,
        hidden: Boolean?,
        animate: Boolean,
        onRestored: () -> Unit
    ) = restore(token, content, hidden, animate, waitUntilShown = false, onRestored = onRestored)

    private fun restore(
        token: Any,
        content: () -> View?,
        hidden: Boolean?,
        animate: Boolean,
        waitUntilShown: Boolean,
        onRestored: () -> Unit
    ) {
        pending?.cancel()
        owner = token
        contentSource = content
        requestedHidden = hidden
        val appBar = layout.appBarLayout
        pending = RestoreAppBarState(
            view = layout,
            animate = animate,
            waitUntilShown = waitUntilShown,
            isHidden = { appBar.seslIsHided() },
            collapse = { appBar.setExpanded(false, animate) },
            destinationView = content,
            isContentSettled = layout.appBarContentStateController::isSettledFor,
            hide = {
                if (appBar.useFloatingToolbar() && appBar.seslIsAllowStateToHide()) {
                    appBar.seslSetHide(animate, true)
                }
            },
            restoreHidden = { hidden },
            onStateRestored = {
                if (hidden != null) layout.appBarContentStateController.preserveRestoredState(content())
                onRestored()
            }
        ).also { it.schedule() }
    }

    fun cancel(token: Any) {
        if (!owns(token)) return
        pending?.cancel()
        pending = null
        owner = null
        contentSource = null
        requestedHidden = null
    }

    companion object {
        fun get(layout: ToolbarLayout): AppBarStateRestorer =
            (layout.getTag(R.id.tag_app_bar_state_restorer) as? AppBarStateRestorer)
                ?: AppBarStateRestorer(layout).also { layout.setTag(R.id.tag_app_bar_state_restorer, it) }
    }
}

/** Applies a saved destination state once its view and the app bar are ready. */
internal class RestoreAppBarState(
    private val view: View,
    private val isHidden: () -> Boolean,
    private val collapse: () -> Unit,
    private val destinationView: () -> View?,
    private val hide: () -> Unit = {},
    private val isContentSettled: (View) -> Boolean = { true },
    private val restoreHidden: () -> Boolean? = { null },
    private val onStateRestored: () -> Unit = {},
    private val animate: Boolean = false,
    private val waitUntilShown: Boolean = false
) {
    private var deadline = 0L
    private var stateChangeRequested = false
    private var shownChecks = 0
    private var skipNextDraw = false
    private var contentDrawnBefore = false
    private var shownWaitStart = 0L
    private var observer: ViewTreeObserver? = null
    private val timeout = Runnable { cancel() }
    private val initialRestore = Runnable {
        if (!isPending()) cancel() else if (reconcile()) finish()
    }
    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        if (!isPending()) {
            cancel()
            true
        } else if (reconcile()) {
            finish()
            true
        } else if (skipNextDraw) {
            skipNextDraw = false
            false
        } else {
            // seslSetHide/setExpanded enqueue a layout. Do not draw the incoming
            // content with the outgoing app-bar position while that layout is pending.
            // An animated request glides instead: every offset frame relayouts the
            // occlusion-padded content, so vetoing here would skip the whole glide.
            animate || !stateChangeRequested || !view.isLayoutRequested
        }
    }

    fun schedule() {
        cancel()
        contentDrawnBefore = destinationView()?.let { it.isAttachedToWindow && it.isLaidOut } == true
        deadline = SystemClock.uptimeMillis() + 400
        if (view.isAttachedToWindow) {
            observer = view.viewTreeObserver.also { it.addOnPreDrawListener(preDraw) }
            // A pager may request restoration from inside pre-draw. Schedule one
            // frame callback so a newly added listener does not need another
            // unrelated invalidation before it can apply the saved state.
            view.postOnAnimation(initialRestore)
            view.postDelayed(timeout, 400)
        }
    }

    fun cancel() {
        deadline = 0
        view.removeCallbacks(initialRestore)
        view.removeCallbacks(timeout)
        observer?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDraw)
        observer = null
        stateChangeRequested = false
        shownChecks = 0
        skipNextDraw = false
    }

    /**
     * Whether [content] shows yet, for [waitUntilShown]. Its first frame isn't drawn: a transition starting
     * with it sets its first values (a fade-through's zero alpha) in the same pass. While it stays fully
     * transparent, the restore keeps waiting (up to [FirstShownFrame.MAX_WAIT_MS]), so a slow fade-in can't
     * outlast it.
     */
    private fun isShown(content: View): Boolean {
        if (!waitUntilShown) return true
        val now = SystemClock.uptimeMillis()
        if (shownChecks++ == 0) {
            shownWaitStart = now
            if (!contentDrawnBefore) {
                skipNextDraw = true
                keepWaiting(now)
                return false
            }
        }
        if (FirstShownFrame.isShowing(content) || now - shownWaitStart >= FirstShownFrame.MAX_WAIT_MS) return true
        keepWaiting(now)
        return false
    }

    private fun keepWaiting(now: Long) {
        deadline = now + 400
        view.removeCallbacks(timeout)
        view.postDelayed(timeout, 400)
    }

    private fun finish() {
        onStateRestored()
        cancel()
    }

    private fun reconcile(): Boolean {
        // Once requested, only the target state matters. An animated offset keeps
        // requesting layouts (bottom-occlusion padding) until it lands.
        if (stateChangeRequested) return restoreHidden()?.let { isHidden() == it } ?: false
        // A previously requested app-bar action can still be waiting for layout
        // when another destination arrives. Observe its result before deciding.
        if (view.isLayoutRequested) return false
        val content = destinationView()
        if (content != null && content.isAttachedToWindow) {
            // A native scroll can hide the header before moving the first row.
            // Its destination state is authoritative even when the list cannot
            // yet scroll upward. An empty/loading hierarchy must not discard it.
            if (restoreHidden() == true) {
                if (isHidden()) return true
                if (!isShown(content)) return false
                stateChangeRequested = true
                hide()
                return false
            }
            if (restoreHidden() == false) {
                if (!isHidden()) return true
                if (!isShown(content)) return false
                stateChangeRequested = true
                collapse()
                return false
            }
            // With no saved value, layout changes determine the state. Navigation
            // waits for that result solely to record the destination's initial state.
            return content.isLaidOut && !content.isLayoutRequested && isContentSettled(content)
        }
        return false
    }

    fun isPending() = deadline != 0L && SystemClock.uptimeMillis() < deadline && view.isAttachedToWindow
}

