package dev.oneuiproject.oneui.delegates

import android.graphics.Color
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.annotation.ColorInt
import androidx.core.util.SeslBottomFadingEdgeOverrides
import androidx.core.util.SeslTopFadingEdgeOverrides
import androidx.core.view.doOnAttach
import androidx.core.view.updatePadding
import androidx.core.view.updatePaddingRelative
import androidx.core.widget.NestedScrollView
import androidx.core.widget.SeslScrollable
import androidx.fragment.app.Fragment
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import androidx.reflect.DeviceInfo.isOneUI
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.layout.ToolbarLayout
import java.lang.ref.WeakReference

/**
 * Binds the host's [SeslScrollable] to a [ToolbarLayout]'s floating layouts,
 * applies fading edges, and dynamically manages bottom padding/offset so that list
 * items are not obscured by floating bottom layouts when scrolled all the way down.
 * Reusable by both fragments and activities via [FloatingScrollHost] and the
 * [ToolbarLayoutHost].
 */
class FloatingScrollDelegate(
    private val scrollableHost: FloatingScrollHost,
    private val toolbarLayoutHost: ToolbarLayoutHost
) {

    /**
     * Contract for activity hosts and provides the [ToolbarLayout].
     */
    interface ToolbarLayoutHost {
        /** Returns the host's [ToolbarLayout]. */
        fun getLayout(): ToolbarLayout
    }

    /**
     * Contract for fragment or activity hosts that drive a [FloatingScrollDelegate].
     */
    interface FloatingScrollHost : LifecycleOwner {
        /**
         * Returns the scrolling view to bind to the [ToolbarLayout]'s floating
         * layouts. Must return a [RecyclerView] or [NestedScrollView] or null.
         */
        fun getScrollingView(): SeslScrollable?

        /**
         * Whether the scrolling view's top fading edge should extend behind the
         * floating toolbar. This is false by default.
         */
        fun shouldExtendEdgeEffectTop(): Boolean = false

        /**
         * Whether the scrolling view's bottom fading edge should extend behind
         * the floating bottom bar. This is false by default.
         */
        fun shouldExtendEdgeEffectBottom(): Boolean = false

        /**
         * Optional overlay color for both fading edges. By default, content fades
         * to transparency, revealing the actual background, including gradients,
         * images and animations. Return a color to explicitly use a solid overlay.
         * [Color.TRANSPARENT] also selects the default background-revealing mode.
         */
        @ColorInt
        fun getFadingEdgeColor(): Int? = null

        /**
         * Optional custom top fading edge slot overrides, layered on top of the
         * fading edge enabled via [shouldExtendEdgeEffectTop]. The overrides only
         * customize the top edge; the bottom fading edge is unaffected.
         */
        fun getTopFadingEdgeOverrides(): SeslTopFadingEdgeOverrides? = null


        /**
         * Optional custom top fading edge slot overrides, layered on bottom of the
         * fading edge enabled via [shouldExtendEdgeEffectBottom]. The overrides only
         * customize the bottom edge; the top fading edge is unaffected.
         */
        fun getBottomFadingEdgeOverrides(): SeslBottomFadingEdgeOverrides? = null

        /**
         * Whether to automatically adjust the scrolling view's bottom padding to
         * avoid obscured by floating bottom layouts. This is false by default.
         */
        fun autoApplyBottomPadding(): Boolean = false

        /**
         * Called when the required [bottom occlusion][ToolbarLayout.getBottomOcclusion]
         * changes due to floating bottom layouts (e.g., search bar, custom footers or action mode bar
         * ) or system navigation bar.
         *
         * Useful when using custom adapter footers or custom layout insets instead
         * of [autoApplyBottomPadding].
         *
         * @param bottomOcclusion the current [bottom occlusion][ToolbarLayout.getBottomOcclusion].
         * @param navBarInset the extra bottom offset in pixels due to the system navigation bar
         * @param ablCurrentHeight the current visible height of the AppBarLayout computed by adding
         * its static height and scrolled vertical offset.
         */
        fun onBottomOcclusionChanged(
            bottomOcclusion: Int,
            navBarInset: Int,
            ablCurrentHeight: Int
        ) { }
    }

    private var boundScrollable: WeakReference<View>? = null
    private var currentOcclusion: Int? = null
    private val scrollLocation = IntArray(2)
    private val toolbarLocation = IntArray(2)
    private var layoutObserver: ViewTreeObserver? = null
    private val layoutListener = ViewTreeObserver.OnGlobalLayoutListener {
        updateScrollableBottomPadding()
    }
    private val positionListener = ViewTreeObserver.OnPreDrawListener {
        // Native nested scrolling offsets ancestors without requesting layout.
        updateScrollableBottomPadding()
        true
    }
    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(view: View) = observeLayout(view)
        override fun onViewDetachedFromWindow(view: View) = stopObservingLayout()
    }

    private fun observeLayout(view: View) {
        stopObservingLayout()
        layoutObserver = view.viewTreeObserver.also {
            it.addOnGlobalLayoutListener(layoutListener)
            it.addOnPreDrawListener(positionListener)
        }
    }

    private fun stopObservingLayout() {
        layoutObserver?.takeIf { it.isAlive }?.let {
            it.removeOnGlobalLayoutListener(layoutListener)
            it.removeOnPreDrawListener(positionListener)
        }
        layoutObserver = null
    }

    private val occlusionObserver =
        ToolbarLayout.OnBottomOcclusionChangedListener { occlusion, navBarInset, ablCurrentHeight ->
            currentOcclusion = occlusion
            updateScrollableBottomPadding()
            scrollableHost.onBottomOcclusionChanged(occlusion, navBarInset, ablCurrentHeight)
        }

    /**
     * Binds the host's scrolling view to the [ToolbarLayout]'s floating
     * layouts and applies fading edges. This automatically sets the scrolling view
     * `clipToPadding` property to false.
     *
     * This must be called after the host's view hierarchy is inflated,
     * otherwise [FloatingScrollHost.getScrollingView] returns null and the
     * binding is skipped.
     */
    fun bind() {
        val toolbarLayout = toolbarLayoutHost.getLayout()

        val scrollable = scrollableHost.getScrollingView() ?: run {
            // Always register bottomOverlapListener regardless it hosted a scrollable or not.
            // This invokes the callback, which calls updateScrollableBottomPadding,immediately
            toolbarLayout.addOnBottomOcclusionChangedListener(scrollableHost, occlusionObserver)
            return
        }

        if (scrollable !is ViewGroup) return
        if (toolbarLayout.activeScrollable === scrollable && boundScrollable?.get() === scrollable) {
            // A prior unbind() (e.g. fragment pause→resume without view recreation)
            // removed the observer but left activeScrollable bound. Re-register so the
            // last occlusion is replayed and future changes are delivered.
            toolbarLayout.addOnBottomOcclusionChangedListener(scrollableHost, occlusionObserver)
            return
        }

        scrollable.clipToPadding = false

        unbind()

        // assigns `boundScrollable`
        captureNativePadding(scrollable)

        scrollable.doOnAttach {
            // doOnAttach callback may run after the host paused or discarded this view.
            if (boundScrollable?.get() === scrollable) {
                // Ancestor movement (e.g. a NavHost below the app bar) can change
                // clipping without changing the scrollable's own layout bounds.
                observeLayout(scrollable)
                scrollable.applyFadingEdges()
                setupBinding(scrollable, force = true)
            }
        }

        scrollable.addOnAttachStateChangeListener(attachListener)
    }

    /**
     * Unbinds the current scrolling view, removes layout and inset listeners from
     * [ToolbarLayout], and clears internal view references to prevent memory leaks.
     *
     * @param restorePadding whether to reset the scrolling view's bottom padding to the
     * value it had before [bind]. Pass `false` when the view stays on screen, such as
     * a host that is paused while the next activity animates in. Resetting the padding
     * there makes a scrolled-to-end view jump. The next [bind] resets and re-applies
     * the padding before the view lays out again.
     */
    @JvmOverloads
    fun unbind(restorePadding: Boolean = true) {
        val toolbarLayout = runCatching { toolbarLayoutHost.getLayout() }.getOrNull()
        if (toolbarLayout != null) {
            toolbarLayout.removeOnBottomOcclusionChangedListener(occlusionObserver)
        } else {
            Log.w(TAG, "unbind() Failed to get toolbarLayout from toolbarLayoutHost.")
        }

        boundScrollable?.get()?.removeOnAttachStateChangeListener(attachListener)
        stopObservingLayout()
        if (restorePadding) restorePadding()

        boundScrollable = null
        currentOcclusion = null
    }

    /**
     * Re-applies the fading edge settings from [FloatingScrollHost] to the current
     * scrolling view. Useful when the host's edge effect config (e.g.,
     * [FloatingScrollHost.shouldExtendEdgeEffectTop] or
     * [FloatingScrollHost.getFadingEdgeColor]) changes after [bind].
     */
    fun refreshFadingEdges() {
        scrollableHost.getScrollingView()?.applyFadingEdges()
    }

    private fun restorePadding() {
        boundScrollable?.get()?.apply {
            setTag(R.id.tag_clipped_bottom_padding, null)
            updatePadding(bottom = (getTag(R.id.tag_base_bottom_padding) as? Int) ?: 0)
        }
    }

    private fun setupBinding(scrollable: SeslScrollable, force: Boolean = false) {
        if ((scrollableHost as? Fragment)?.isResumed == false) {
            return
        }

        val toolbarLayout = runCatching { toolbarLayoutHost.getLayout() }.getOrNull()
        if (toolbarLayout == null) {
            Log.w(TAG, "setupBinding() Failed to get toolbarLayout from toolbarLayoutHost.")
            return
        }

        if (!force && toolbarLayout.activeScrollable === scrollable) {
            Log.i(TAG, "setupBinding() called with already bound scrollable.")
            return
        }

        toolbarLayout.bindScrollable(scrollable)
        // This invokes the callback, which calls updateScrollableBottomPadding,immediately
        toolbarLayout.addOnBottomOcclusionChangedListener(scrollableHost, occlusionObserver)
    }

    private fun captureNativePadding(view: View) {
        // Always re-assert boundScrollable: a prior unbind() nulls it, and skipping
        // the assignment for an already-tagged view would keep updateScrollableBottomPadding's
        // bound-check failing forever, so the live view never gets its padding back.
        if (view.getTag(R.id.tag_base_bottom_padding) == null) {
            view.setTag(R.id.tag_base_bottom_padding, view.paddingBottom)
        } else if (boundScrollable?.get() !== view && !scrollableHost.autoApplyBottomPadding()) {
            // Re-binding a view whose padding may still hold the previous occlusion
            // after opting out: restore the captured base. With auto padding on, keep
            // the current value; the next update recomputes it from the base. A host
            // bound in onStart is visible (back gesture, return animation) but only
            // applies the occlusion once resumed, and the base would clamp its scroll.
            view.updatePadding(bottom = (view.getTag(R.id.tag_base_bottom_padding) as? Int) ?: 0)
        }
        boundScrollable = WeakReference(view)
    }

    private fun updateScrollableBottomPadding() {
        if (!scrollableHost.autoApplyBottomPadding()) return

        val toolbarLayout = runCatching { toolbarLayoutHost.getLayout() }.getOrNull() ?: return
        val scrollable = toolbarLayout.activeScrollable ?: return
        val view = scrollable as? View ?: return

        // A recreated host view (fragment replace) can leave activeScrollable pointing
        // at the destroyed instance, so padding would land on a dead view. Re-assert
        // the host's live scrollable once; afterwards activeScrollable matches and
        // this branch no longer runs.
        val hostView = runCatching { scrollableHost.getScrollingView() }.getOrNull()
        if (hostView != null && hostView !== scrollable) {
            setupBinding(hostView, force = true)
            return
        }

        // Another host sharing this ToolbarLayout is currently bound; its
        // delegate manages the padding for its own scrollable. Checked via
        // the weak ref instead of the host, as this runs during layout and
        // the host's view may already be destroyed.
        if (boundScrollable?.get() !== scrollable) return

        // Unknown until the occlusion listener is registered (setupBinding, once resumed).
        // Layout passes before that, e.g. a host started under a back gesture, keep the
        // current padding; computing with 0 would drop the bottom bar's share and clamp.
        val currentOcclusion = this.currentOcclusion ?: return

        val initialPadding = (view.getTag(R.id.tag_base_bottom_padding) as? Int) ?: 0
        // The app-bar scrolling behavior can lay the content below the visible
        // coordinator bottom, including when the IME is hidden. Include that
        // clipped portion in the scroll range so the final item clears the footer.
        val clippedBottom = if (view.isLaidOut) {
            view.getLocationInWindow(scrollLocation)
            toolbarLayout.getLocationInWindow(toolbarLocation)
            (scrollLocation[1] + view.height - toolbarLocation[1] -
                toolbarLayout.height + toolbarLayout.paddingBottom).coerceAtLeast(0)
        } else 0
        val targetBottomPadding = initialPadding + currentOcclusion + clippedBottom
        view.setTag(R.id.tag_clipped_bottom_padding, clippedBottom)

        // updatePaddingRelative() requests layout even when the value is unchanged.
        // Combined with the global layout listener, a no-op write keeps
        // re-triggering itself and the app-bar content never settles.
        if (view.paddingBottom == targetBottomPadding) return

        Log.d(TAG, "updateScrollableBottomPadding: $targetBottomPadding (initial: $initialPadding)")

        view.updatePaddingRelative(bottom = targetBottomPadding)
    }

    /**
     * Applies OneUI fading edges to this scrollable according to the current
     * [FloatingScrollHost] configuration.
     *
     * SESL interprets a zero color as an alpha mask, so the real backdrop remains
     * visible without sampling a color or tracking background changes. A host's
     * explicit [FloatingScrollHost.getFadingEdgeColor] retains the overlay behavior.
     *
     * [FloatingScrollHost.shouldExtendEdgeEffectTop] /
     * [FloatingScrollHost.shouldExtendEdgeEffectBottom] control whether the top and
     * bottom fades extend behind the floating toolbar / bottom bar respectively. Any
     * [FloatingScrollHost.getTopFadingEdgeOverrides] are applied last and customize the
     * top edge only, leaving the bottom fade untouched.
     */
    private fun SeslScrollable.applyFadingEdges() {
        val scrollable = this
        val extendTop = scrollableHost.shouldExtendEdgeEffectTop()
        val extendBottom = scrollableHost.shouldExtendEdgeEffectBottom()
        val fadingEdgeColor = scrollableHost.getFadingEdgeColor() ?: Color.TRANSPARENT
        val topFadingEdgeOverrides = scrollableHost.getTopFadingEdgeOverrides()
        val bottomFadingEdgeOverrides = scrollableHost.getBottomFadingEdgeOverrides()

        // Runtime shader XFERMODE_SRC_OVER_SHADER selected for non-transparent
        // fading edge color (on API37+) is not working properly (grainy)
        // on non-oneui device
        val forceLegacyShader = !isOneUI() && fadingEdgeColor != Color.TRANSPARENT
        when (scrollable) {
            is RecyclerView -> {
                if (forceLegacyShader) scrollable.seslSetForceLegacyFadingEdgeXfermode(true)
                scrollable.seslSetFadingEdgeEnabled(true, extendTop, extendBottom)
                scrollable.seslSetFadingEdgeColor(fadingEdgeColor)
                topFadingEdgeOverrides?.let { scrollable.seslSetTopFadingEdgeOverrides(it) }
                bottomFadingEdgeOverrides?.let { scrollable.seslSetBottomFadingEdgeOverrides(it) }
            }

            is NestedScrollView -> {
                if (forceLegacyShader) scrollable.seslSetForceLegacyFadingEdgeXfermode(true)
                scrollable.seslSetFadingEdgeEnabled(true, extendTop, extendBottom)
                scrollable.seslSetFadingEdgeColor(fadingEdgeColor)
                topFadingEdgeOverrides?.let { scrollable.seslSetTopFadingEdgeOverrides(it) }
                bottomFadingEdgeOverrides?.let { scrollable.seslSetBottomFadingEdgeOverrides(it) }
            }
        }
    }

    companion object {
        const val TAG = "FloatingScrollDelegate"
    }
}
