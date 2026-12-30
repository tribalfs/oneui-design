package dev.oneuiproject.oneui.layout.internal.controller

import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.core.widget.SeslScrollable
import androidx.recyclerview.widget.RecyclerView
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.isDescendantOf
import dev.oneuiproject.oneui.layout.ToolbarLayout
import java.lang.ref.WeakReference

/** Reconciles content changes after layout and native floating bounds have settled. */
internal class AppBarContentStateController(private val layout: ToolbarLayout) {
    private var observer: ViewTreeObserver? = null
    private var layoutChanged = true
    private var lastState: ContentState? = null
    private var settledContent: View? = null
    private var restoredContent: View? = null
    private var imeLayoutPending = false
    private var lastBound: WeakReference<View>? = null
    // SESL's floating groups unbind their scrollable when the layout detaches. A destination
    // rebinds its own as it resumes, but a hierarchy only reattached never does.
    private var unboundByDetach: WeakReference<View>? = null
    private val globalLayout = ViewTreeObserver.OnGlobalLayoutListener { layoutChanged = true }

    init {
        layout.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                observeLayout()
                // Detaching clears isLaidOut, and an unchanged hierarchy added back is laid out
                // only at its root. The rebind and the content state wait for the scrollable and
                // the views around it to be laid out again.
                unboundByDetach?.get()?.requestLayout()
            }

            override fun onViewDetachedFromWindow(view: View) {
                observer?.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(globalLayout)
                observer = null
                lastState = null
                settledContent = null
                restoredContent = null
                imeLayoutPending = false
                unboundByDetach = lastBound
            }
        })
        if (layout.isAttachedToWindow) observeLayout()
    }

    private fun observeLayout() {
        observer = layout.viewTreeObserver.also { it.addOnGlobalLayoutListener(globalLayout) }
        layoutChanged = true
    }

    fun onContentBound(scrollable: SeslScrollable) {
        lastBound = (scrollable as? View)?.let { WeakReference(it) }
        unboundByDetach = null
        layoutChanged = true
        layout.invalidate()
    }

    fun isSettledFor(content: View): Boolean = settledContent === content &&
        !layout.isLayoutRequested && !layout.appBarLayout.isLayoutRequested

    /** Establishes a baseline so the restored header's own layout cannot undo a saved state. */
    fun preserveRestoredState(content: View?) {
        restoredContent = content
        if (content != null && boundScrollable(content) == null && content.hasVisibleScrollable()) return
        val state = content?.let { readState(it) } ?: return
        lastState = state
        settledContent = content
        restoredContent = null
    }

    /** Runs from the inset controller after publishing this frame's native available bounds. */
    fun onBottomGeometryReady(): Boolean {
        // A stopped activity's window is invisible, so nothing in it is shown. That is not
        // content going away: reading it would collapse a hidden header on return.
        if (!layout.isShown) return true
        if (layout.isImeAnimationRunning) {
            imeLayoutPending = true
            return true
        }
        val restorer = AppBarStateRestorer.get(layout)
        val content = restorer.currentContent() ?: run {
            if (restorer.hasContentOwner()) return true // The incoming view is not committed yet.
            (layout.activeScrollable as? View)?.takeIf { it.isDescendantOf(layout) } ?: layout.mainContainer
        }
        if (restoredContent !== content) restoredContent = null
        // A primary destination can lay out before its fragment reaches RESUMED.
        // Bind an explicit scrolling root now so its first frame uses its own
        // native bounds. Pager containers continue to bind their selected page.
        if (content is SeslScrollable && boundScrollable(content) == null && content.isShown &&
            content.isLaidOut && !content.isLayoutRequested &&
            (content !is RecyclerView || !content.hasPendingAdapterUpdates())) {
            layout.bindScrollable(content)
        }
        // Rebind the scrollable the detach unbound, while it is still this content's and nothing
        // else was bound since.
        unboundByDetach?.get()?.let { previous ->
            if (previous !is SeslScrollable || layout.activeScrollable != null) return@let
            if ((previous === content || (content is ViewGroup && previous.isDescendantOf(content))) && previous.isShown &&
                previous.isLaidOut && !previous.isLayoutRequested) {
                layout.bindScrollable(previous)
            }
        }
        val bound = boundScrollable(content)
        val availableBottom = availableBottom(bound)
        if (!layoutChanged && !imeLayoutPending && lastState?.content === content && lastState?.scrollable === bound &&
            lastState?.availableBottom == availableBottom && lastState?.shown == content.isShown) return true

        val state = readState(content) ?: run {
            settledContent = null
            return true // Layout/binding will trigger another check; keep the current frame drawable.
        }
        layoutChanged = false
        // Keyboard insets and focus scrolling resize the viewport without changing
        // its content. Preserve the header through that transition, including its
        // final layout, while still reconciling content replaced or updated during it.
        val imeViewportChange = imeLayoutPending && lastState?.let {
            it.content === state.content && it.scrollable === state.scrollable &&
                it.contentHeight == state.contentHeight && it.itemCount == state.itemCount &&
                it.shown == state.shown
        } == true
        imeLayoutPending = false
        // Scroll eligibility can change when the header moves and automatic
        // padding follows it. Only content geometry should trigger correction.
        val changed = lastState?.copy(canHide = state.canHide, canScrollUp = state.canScrollUp) != state
        val previousState = lastState
        lastState = state
        settledContent = content
        if (restoredContent === content) {
            if (bound != null || !content.hasVisibleScrollable()) restoredContent = null
            return true
        }
        if (!changed || imeViewportChange || restorer.isRestoringSavedState()) {
            return true
        }

        val appBar = layout.appBarLayout
        if (!appBar.useFloatingToolbar()) return true
        // Content changes must not initiate HIDE: a panel animation or focus-driven
        // relayout can run while the content is scrolled. Forcing HIDE here snaps
        // the header and changes the scroll range in the middle of that layout.
        // Native nested scrolling and explicit requests own entry into HIDE.
        if (!appBar.seslIsHided() || state.canHide) return true
        val sameContent = previousState?.content === state.content &&
            previousState.scrollable === state.scrollable
        // Growing content does not invalidate a header hidden by the user.
        // In particular, the first frames of an expanding panel can still fit
        // before its later frames need scrolling.
        if (sameContent && state.contentHeight > previousState.contentHeight &&
            previousState.copy(contentHeight = state.contentHeight, canHide = state.canHide,
                canScrollUp = state.canScrollUp) == state) return true
        appBar.setExpanded(false, sameContent)
        settledContent = null
        return false // Draw after the requested app-bar layout has completed.
    }

    private fun boundScrollable(content: View): View? = (layout.activeScrollable as? View)?.takeIf {
        it === content || (content is ViewGroup && it.isDescendantOf(content))
    }

    private fun availableBottom(scrollable: View?): Int {
        val bounds = (scrollable as? SeslScrollable)?.seslGetAvailableBounds() ?: return 0
        val appBar = layout.appBarLayout
        // Normalize to COLLAPSED so a header offset alone is not a content change.
        return bounds.bottom + appBar.bottom - appBar.seslGetCollapsedHeight().toInt()
    }

    private fun readState(content: View): ContentState? {
        val appBar = layout.appBarLayout
        if (layout.isLayoutRequested || appBar.isLayoutRequested || !appBar.isLaidOut || appBar.height == 0 ||
            !content.isAttachedToWindow || !content.isLaidOut) return null
        val scrollFlags = content.scrollFlagsInHierarchy()
        val canScroll = scrollFlags.resolve(SCROLL_ANY) ?: return null
        val canScrollUp = scrollFlags.resolve(SCROLL_UP) ?: return null
        val scrollable = boundScrollable(content)
        // An empty placeholder can be corrected immediately. Nonempty content
        // needs its own native bounds, rather than those of the outgoing view.
        if (scrollable == null && content.hasVisibleScrollable(withContent = true)) return null
        val canHide = when {
            canScroll -> true
            scrollable == null || !scrollable.isShown -> false
            scrollable is NestedScrollView && (scrollable.getChildAt(0)?.height ?: 0) == 0 -> false
            else -> {
                val manager = layout.floatingToolbarLayout.getFloatingScrollableManager()
                if (!manager.isValidCondition(scrollable)) return null
                // Native adapters include floating bottom bounds. A signed range
                // checks whether content would fit after restoring the collapsed header.
                val range = appBar.bottom - appBar.seslGetCollapsedHeight().toInt()
                !manager.isInScreen(layout.adpCoordinatorLayout.height, appBar.bottom, range) &&
                    !scrollable.fitsWithoutViewportStretch(range)
            }
        }
        val child = (scrollable as? NestedScrollView)?.getChildAt(0)
        // Automatic clipping compensation changes with the header's own offset.
        // It must not turn a manual header movement into a content change.
        val scrollPadding = (scrollable?.paddingBottom ?: content.paddingBottom) -
            ((scrollable?.getTag(R.id.tag_clipped_bottom_padding) as? Int) ?: 0)
        return ContentState(content, scrollable, layout.width, layout.height, layout.paddingBottom,
            appBar.seslGetCollapsedHeight().toInt(), availableBottom(scrollable),
            when (scrollable) {
                is RecyclerView -> scrollable.computeVerticalScrollRange()
                is NestedScrollView -> if (scrollable.isFillViewport && child is ViewGroup) {
                    // fillViewport adds empty space as automatic padding shrinks.
                    // Track the content's end, as the native fit adapter does,
                    // rather than interpreting that stretch as new content.
                    child.contentHeightWithoutViewportStretch()
                } else child?.height ?: 0
                else -> content.height
            }, when (scrollable) {
                is RecyclerView -> scrollable.adapter?.itemCount ?: 0
                is NestedScrollView -> (child as? ViewGroup)?.childCount ?: 0
                else -> 0
            }, scrollPadding, canHide, canScrollUp, content.isShown)
    }

    private data class ContentState(
        val content: View,
        val scrollable: View?,
        val width: Int,
        val height: Int,
        val bottomPadding: Int,
        val collapsedHeight: Int,
        val availableBottom: Int,
        val contentHeight: Int,
        val itemCount: Int,
        val scrollPadding: Int,
        val canHide: Boolean,
        val canScrollUp: Boolean,
        val shown: Boolean
    )
}

private fun View.hasVisibleScrollable(withContent: Boolean = false): Boolean {
    if (!isVisible) return false
    if (this is RecyclerView) return !withContent || (adapter?.itemCount ?: 0) > 0
    if (this is NestedScrollView) return !withContent || (getChildAt(0)?.height ?: 0) > 0
    if (this is ViewGroup) {
        for (index in 0 until childCount) if (getChildAt(index).hasVisibleScrollable(withContent)) return true
    }
    return false
}

private const val SCROLL_ANY = 1
private const val SCROLL_UP = 1 shl 1
private const val SCROLL_PENDING = 1 shl 2

/**
 * Collects in a single walk whether any visible view can scroll vertically ([SCROLL_ANY]) or up
 * ([SCROLL_UP]), and whether part of the hierarchy has not finished laying out or updating its
 * adapter ([SCROLL_PENDING]).
 */
private fun View.scrollFlagsInHierarchy(isRoot: Boolean = true): Int {
    if (!isVisible) return 0
    // isLaidOut resets on detach and stays false when a reattached child's parent skips
    // onLayout (same size, no layout request), e.g. a RecyclerView item scrolled back in.
    // Below the root, only a layout request means the geometry is unsettled.
    if ((isRoot && !isLaidOut) || isLayoutRequested ||
        (this is RecyclerView && hasPendingAdapterUpdates())) return SCROLL_PENDING
    var flags = when {
        canScrollVertically(-1) -> SCROLL_ANY or SCROLL_UP
        canScrollVertically(1) -> SCROLL_ANY
        else -> 0
    }
    if (this is ViewGroup) {
        for (index in 0 until childCount) {
            if (flags and SCROLL_UP != 0) break // Scrolling up implies SCROLL_ANY.
            flags = flags or getChildAt(index).scrollFlagsInHierarchy(isRoot = false)
        }
    }
    return flags
}

/** Null means the flag is unset while part of the hierarchy is still pending. */
private fun Int.resolve(flag: Int): Boolean? = when {
    this and flag != 0 -> true
    this and SCROLL_PENDING != 0 -> null
    else -> false
}

/**
 * fillViewport can stretch MATCH_PARENT containers nested inside its direct child.
 * Their blank space follows the toolbar offset and is not a content-size change.
 * Keep explicit minimum heights and fixed/wrap-content child geometry intact.
 */
/**
 * The native fit check measures the last child as laid out, so fillViewport stretches a match-parent
 * last child to the viewport and short content never fits. Compare the content's own end instead.
 */
private fun View.fitsWithoutViewportStretch(appBarRange: Int): Boolean {
    if (this !is NestedScrollView || !isFillViewport) return false
    val child = getChildAt(0) as? ViewGroup ?: return false
    val availBottom = seslGetAvailableBounds()?.bottom ?: return false
    return child.top + child.contentHeightWithoutViewportStretch() <= availBottom + appBarRange
}

private fun ViewGroup.contentHeightWithoutViewportStretch(): Int {
    var bottom = paddingTop
    for (index in 0 until childCount) {
        val child = getChildAt(index)
        if (!child.isVisible) continue
        val childHeight = if (child is ViewGroup &&
            child.layoutParams.height == ViewGroup.LayoutParams.MATCH_PARENT) {
            child.contentHeightWithoutViewportStretch()
        } else child.height
        val bottomMargin = (child.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
        bottom = maxOf(bottom, child.top + childHeight + bottomMargin)
    }
    return maxOf(minimumHeight, bottom + paddingBottom)
}
